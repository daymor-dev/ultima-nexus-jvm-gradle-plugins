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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.Usage
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.process.CommandLineArgumentProvider
import java.io.File

/**
 * Hands a generated Kotlin Multiplatform client from the application that generates it to the
 * multiplatform module that compiles it.
 *
 * The client targets another toolchain, so the application's annotation processor cannot compile it:
 * it writes the sources to a directory under the application's own build directory instead. That
 * directory is shared through Gradle's variant-aware project dependencies rather than by writing into
 * the other module's source tree: the application exposes it on a consumable configuration marked
 * with a dedicated `Usage`, and the multiplatform module resolves a project dependency on the
 * application with that `Usage` and adds the result to `commonMain`. The resolved files carry the
 * task that produces them, so compiling the multiplatform module compiles the application first without
 * a hand-wired task dependency, and the multiplatform module never reaches into the application's state.
 *
 * The files a user is meant to own — the theme and the per-entity screens, scaffolded once and then left
 * alone — are the exception: they live on as the user's code, so they are written into the multiplatform
 * module's own source set, once, and never regenerated.
 */
object KmpClientSources {

    /**
     * Makes an application generate its multiplatform client into its build directory and expose it.
     *
     * @param project The application project.
     * @param compileJava The compilation whose annotation processor writes the client.
     * @param processorOptions The processor options naming the output directory and the scaffold directory.
     * @param scaffoldDirectory The multiplatform module's own source directory, where scaffolds are written once.
     */
    fun expose(
        project: Project,
        compileJava: TaskProvider<JavaCompile>,
        processorOptions: KmpProcessorOptions,
        scaffoldDirectory: File,
    ) {
        val sources = project.layout.buildDirectory.dir(Defaults.UltimaNexusJvm.KMP_GENERATED_SOURCES_PATH)
        val rootDirectory = project.rootDir

        compileJava.configure {
            options.compilerArgumentProviders.add(DirectoryOptionArgumentProvider(processorOptions.output, sources))
            options.compilerArgumentProviders.add(
                SourceRootOptionArgumentProvider(processorOptions.scaffold, scaffoldDirectory, rootDirectory)
            )
        }
        project.configurations.consumable(Defaults.UltimaNexusJvm.KMP_SOURCES_ELEMENTS) {
            attributes { markKmpSources(project, this) }
            outgoing.artifact(sources) { builtBy(compileJava) }
        }
    }

    /**
     * Makes a multiplatform module resolve the multiplatform client an application generates.
     *
     * @param project The multiplatform project.
     * @param applicationPath The Gradle path of the application that generates the client.
     * @return The configuration resolving to the client's source directory, to be added to `commonMain`.
     */
    fun consume(project: Project, applicationPath: String): Provider<out Configuration> {

        val declared = project.configurations.dependencyScope(Defaults.UltimaNexusJvm.KMP_SOURCES)

        project.dependencies.add(
            Defaults.UltimaNexusJvm.KMP_SOURCES,
            project.dependencies.project(mapOf("path" to applicationPath)),
        )
        return project.configurations.resolvable(Defaults.UltimaNexusJvm.KMP_SOURCES_PATH) {
            extendsFrom(declared.get())
            attributes { markKmpSources(project, this) }
        }
    }

    private fun markKmpSources(project: Project, attributes: AttributeContainer) {
        attributes.attribute(
            Usage.USAGE_ATTRIBUTE,
            project.objects.named(Usage::class.java, Defaults.UltimaNexusJvm.KMP_SOURCES_USAGE),
        )
    }
}

/**
 * The processor options the multiplatform client is generated with.
 *
 * @property output The option naming the directory regenerated sources are written into.
 * @property scaffold The option naming the source directory files a user owns are scaffolded into once.
 */
data class KmpProcessorOptions(val output: String, val scaffold: String)

/**
 * Contributes a `-Aname=<directory>` annotation-processor option naming a source directory the processor
 * writes into once and never again — a file a user owns from then on.
 *
 * Deliberately not an output: the files belong to the user, so the compilation must neither cache nor
 * clean them. Only the directory's path relative to the build root is an `@Input`, keeping the
 * compilation relocatable in the build cache.
 */
class SourceRootOptionArgumentProvider(
    private val optionName: String,
    private val directory: File,
    private val rootDirectory: File,
) : CommandLineArgumentProvider {

    @get:Input
    val relativePath: String get() = directory.relativeTo(rootDirectory).invariantSeparatorsPath

    override fun asArguments(): Iterable<String> = listOf("-A$optionName=${directory.absolutePath}")
}

/**
 * Contributes a `-Aname=<directory>` annotation-processor option naming a directory the processor
 * writes into.
 *
 * The directory is an `@OutputDirectory`, so the compilation that receives the option declares it as
 * an output: it is cached, restored and cleaned with the compilation, and a consumer of the directory
 * depends on the compilation. Only the annotated property is fingerprinted, never the absolute path
 * in the argument, so the compilation stays relocatable in the build cache.
 *
 * A named class rather than a lambda, for the same configuration-cache reason as
 * [ProcessorOptionArgumentProvider].
 */
class DirectoryOptionArgumentProvider(
    private val optionName: String,
    private val outputDirectory: Provider<Directory>,
) : CommandLineArgumentProvider {

    @get:OutputDirectory
    val directory: Provider<Directory> get() = outputDirectory

    override fun asArguments(): Iterable<String> = listOf("-A$optionName=${outputDirectory.get().asFile.absolutePath}")
}
