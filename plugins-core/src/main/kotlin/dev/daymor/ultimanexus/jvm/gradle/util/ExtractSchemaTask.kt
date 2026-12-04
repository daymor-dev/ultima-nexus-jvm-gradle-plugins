/*
 * Copyright (C) 2025 Malcolm Rozé.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.daymor.ultimanexus.jvm.gradle.util

import java.nio.charset.Charset
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import org.gradle.workers.WorkerExecutor

/**
 * Runs the project's annotation processor in its schema-only pass
 * (`javac -proc:only`) so a code generator has a schema to read: the `.proto`
 * contract protoc compiles, the SQL migrations jOOQ derives its tables from.
 *
 * Everything the pass writes lands in [outputDirectory]: the processor's class
 * output in `classes` (resources only, no class is written), its generated
 * sources in `sources`, and every diagnostic of the pass in
 * `javac-diagnostics.txt`, the file the plugins and their documentation name.
 *
 * The pass runs in a worker process on the project's Java toolchain, so the
 * sources are read by the same JDK the normal compile uses. Errors that only
 * concern symbols the schema phase does not generate are expected and kept in
 * the diagnostics file (logged at `--info`); a genuine compile error, a
 * processor that throws, or a pass that emits no schema fails the task. The
 * rule is [SchemaPass.isTolerated].
 */
@CacheableTask
abstract class ExtractSchemaTask : DefaultTask() {

    /** The hand-written Java sources handed to the processor. */
    @get:InputFiles
    @get:SkipWhenEmpty
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    @get:Classpath
    abstract val processorPath: ConfigurableFileCollection

    /** The `-A` option selecting the processor's schema-only pass, as `name=value`. */
    @get:Input
    @get:Optional
    abstract val processorOption: Property<String>

    @get:Input
    abstract val encoding: Property<String>

    /** Where inside [outputDirectory] the processor writes the schema, for example `classes/proto`. */
    @get:Input
    abstract val schemaResourcePath: Property<String>

    /** The extension, without the dot, of the files the schema consists of, for example `proto` or `sql`. */
    @get:Input
    abstract val schemaFileExtension: Property<String>

    /** What the schema is, for failure messages, for example `.proto contract` or `SQL schema`. */
    @get:Input
    abstract val schemaName: Property<String>

    @get:Nested
    abstract val javaLauncher: Property<JavaLauncher>

    /**
     * The worker's maximum heap (for example `1g`). Unset, the worker gets Gradle's worker default, which a
     * `-proc:only` pass -- no method bodies attributed, no classes written -- fits in.
     */
    @get:Internal
    abstract val workerMaxHeapSize: Property<String>

    /** Everything the pass writes: the processor's outputs and the diagnostics file. */
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    /** Every diagnostic of the last pass, tolerated or not. */
    @get:Internal
    val diagnosticsFile get() = outputDirectory.file(DIAGNOSTICS_FILE_NAME)

    @get:Inject
    abstract val workerExecutor: WorkerExecutor

    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @TaskAction
    fun extract() {
        if (processorPath.isEmpty) {
            throw GradleException(
                "$path has no annotation processor to run: the annotationProcessor configuration is empty, " +
                    "but schemaFromAnnotationProcessor says the processor emits the ${schemaName.get()}."
            )
        }
        fileSystemOperations.delete { delete(outputDirectory) }
        val output = outputDirectory.get()
        val classes = output.dir(CLASSES_DIRECTORY_NAME).asFile.apply { mkdirs() }
        val generated = output.dir(SOURCES_DIRECTORY_NAME).asFile.apply { mkdirs() }

        val options = buildList {
            add("-proc:only")
            add("-classpath")
            add(classpath.asPath)
            add("-processorpath")
            add(processorPath.asPath)
            add("-d")
            add(classes.absolutePath)
            add("-s")
            add(generated.absolutePath)
            addAll(RawProcessorOptionArgumentProvider(processorOption).asArguments())
        }

        val queue = workerExecutor.processIsolation {
            forkOptions {
                executable(javaLauncher.get().executablePath.asFile.absolutePath)
                workerMaxHeapSize.orNull?.let { maxHeapSize = it }
            }
        }
        queue.submit(ExtractSchemaAction::class.java) {
            sources.from(this@ExtractSchemaTask.sources)
            compilerOptions.set(options)
            encoding.set(this@ExtractSchemaTask.encoding)
            schemaDirectory.set(output.dir(schemaResourcePath.get()))
            schemaFileExtension.set(this@ExtractSchemaTask.schemaFileExtension)
            schemaName.set(this@ExtractSchemaTask.schemaName)
            diagnosticsFile.set(this@ExtractSchemaTask.diagnosticsFile)
        }
        queue.await()

        val diagnostics = diagnosticsFile.get().asFile
        if (logger.isInfoEnabled && diagnostics.length() > 0) {
            logger.info("$path tolerated diagnostics of the schema pass ($diagnostics):\n${diagnostics.readText()}")
        }
    }

    companion object {
        /** The diagnostics file inside [outputDirectory]. */
        const val DIAGNOSTICS_FILE_NAME = "javac-diagnostics.txt"

        /** The processor's class output inside [outputDirectory], where it writes resources such as the schema. */
        const val CLASSES_DIRECTORY_NAME = "classes"

        /** The processor's generated-source output inside [outputDirectory]. */
        const val SOURCES_DIRECTORY_NAME = "sources"
    }
}

/** The inputs of one schema pass inside the worker. */
interface ExtractSchemaParameters : WorkParameters {
    val sources: ConfigurableFileCollection

    val compilerOptions: ListProperty<String>

    val encoding: Property<String>

    val schemaDirectory: DirectoryProperty

    val schemaFileExtension: Property<String>

    val schemaName: Property<String>

    val diagnosticsFile: RegularFileProperty
}

/**
 * Runs [SchemaPass] in the worker, writes its diagnostics file and fails the
 * work item with the verdict's message.
 */
abstract class ExtractSchemaAction : WorkAction<ExtractSchemaParameters> {

    override fun execute() {
        val diagnosticsFile = parameters.diagnosticsFile.get().asFile
        val result = SchemaPass.compile(
            parameters.compilerOptions.get(),
            parameters.sources.files.sorted(),
            Charset.forName(parameters.encoding.get())
        )
        diagnosticsFile.parentFile.mkdirs()
        diagnosticsFile.writeText(SchemaPass.describe(result))
        val expected = ExpectedSchema(
            parameters.schemaDirectory.get().asFile,
            parameters.schemaFileExtension.get(),
            parameters.schemaName.get()
        )
        SchemaPass.verdict(result, expected, diagnosticsFile)?.let { throw GradleException(it) }
    }
}
