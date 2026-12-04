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

package dev.daymor.ultimanexus.jvm.gradle.task

import dev.daymor.ultimanexus.jvm.gradle.util.QualityToolsJson
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Writes the description of one project's static analysis tools and source sets to a JSON fragment.
 *
 * The fragment is merged into the single export file by [ExportQualityToolsTask]. Everything the task reads is
 * a declared input; classpaths are file collections resolved when the task executes, not when the build is
 * configured, so the task is compatible with the configuration cache and is up to date when nothing changed.
 */
@DisableCachingByDefault(because = "The output records absolute paths of the local machine")
abstract class ExportProjectQualityToolsTask : DefaultTask() {

    @get:Input
    abstract val projectPath: Property<String>

    @get:Input
    abstract val projectDirectory: Property<String>

    @get:Input
    abstract val buildDirectory: Property<String>

    /**
     * The class directories of the main source set, read only to tell whether the project has been compiled.
     * Declared so that a compile between two exports re-runs the export, and ordered after the compile task
     * with `mustRunAfter` (not a dependency: the export never compiles). The collection carries no task
     * dependency; the plugin fills it with plain files.
     */
    @get:InputFiles
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mainClassesDirs: ConfigurableFileCollection

    @get:Nested
    abstract val checkstyle: QualityToolSpec

    @get:Nested
    abstract val pmd: QualityToolSpec

    @get:Nested
    abstract val spotbugs: QualityToolSpec

    @get:Nested
    abstract val sourceSets: NamedDomainObjectContainer<QualitySourceSetSpec>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    /** Holds configuration text materialised for the tools, one file per tool. */
    @get:OutputDirectory
    abstract val configDirectory: DirectoryProperty

    @TaskAction
    fun export() {
        val configDir = configDirectory.get().asFile
        configDir.deleteRecursively()
        configDir.mkdirs()

        val compiled = mainClassesDirs.files.any { it.exists() }
        val notCompiled = "Rule suppressions emitted by annotation processors are not merged: the project has not been compiled."
        val tools = linkedMapOf<String, Any?>()
        if (checkstyle.enabled.getOrElse(false)) tools["checkstyle"] = toolEntry(checkstyle, configDir, "checkstyle.xml")
        if (pmd.enabled.getOrElse(false)) {
            tools["pmd"] = toolEntry(pmd, configDir, "pmd-ruleset.xml", if (compiled) emptyList() else listOf(notCompiled))
        }
        if (spotbugs.enabled.getOrElse(false)) {
            tools["spotbugs"] = toolEntry(spotbugs, configDir, "spotbugs-filter.xml", if (compiled) emptyList() else listOf(notCompiled))
        }

        val project = linkedMapOf<String, Any?>(
            "path" to projectPath.get(),
            "dir" to projectDirectory.get(),
            "buildDir" to buildDirectory.get(),
            "tools" to tools,
            "sourceSets" to sourceSets.sortedBy { it.name }.map { sourceSetEntry(it) },
        )

        val out = outputFile.get().asFile
        out.parentFile.mkdirs()
        out.writeText(QualityToolsJson.render(project), Charsets.UTF_8)
    }

    private fun toolEntry(
        spec: QualityToolSpec,
        configDir: File,
        textFileName: String,
        notes: List<String> = emptyList(),
    ): Map<String, Any?> {
        val configFile: String? =
            spec.configText.orNull?.let { text ->
                File(configDir, textFileName).also { it.writeText(text, Charsets.UTF_8) }.absolutePath
            }
        return linkedMapOf(
            "version" to spec.version.orNull,
            "classpath" to paths(spec.classpath),
            "extraClasspath" to paths(spec.extraClasspath),
            "configFiles" to spec.configFiles.files.filter { it.exists() }.map { it.absolutePath },
            "absent" to spec.configFiles.files.filterNot { it.exists() }.map { absentEntry(it) },
            "notes" to notes,
            "configText" to configFile,
            "configProperties" to spec.configProperties.get().toSortedMap(),
            "settings" to spec.settings.get().toSortedMap(),
        )
    }

    private fun sourceSetEntry(spec: QualitySourceSetSpec): Map<String, Any?> {
        val args = spec.compilerArgs.get()
        return linkedMapOf(
            "name" to spec.name,
            "javaSourceDirs" to spec.javaSourceDirs.get(),
            "resourceDirs" to spec.resourceDirs.get(),
            "classesDirs" to spec.classesDirs.get(),
            "generatedSourcesDir" to spec.generatedSourcesDir.orNull,
            "compileClasspath" to spec.compileClasspath.get(),
            "runtimeClasspath" to spec.runtimeClasspath.get(),
            "annotationProcessorPath" to spec.annotationProcessorPath.get(),
            "toolchainLanguageVersion" to spec.toolchainLanguageVersion.orNull,
            "release" to spec.release.orNull,
            "sourceCompatibility" to spec.sourceCompatibility.orNull,
            "targetCompatibility" to spec.targetCompatibility.orNull,
            "javac" to linkedMapOf(
                "compilerArgs" to args,
                "encoding" to spec.encoding.orNull,
                "parameters" to args.contains("-parameters"),
                "release" to spec.release.orNull,
            ),
            "pmd" to linkedMapOf(
                "ruleSetFiles" to spec.pmdRuleSetFiles.files.filter { it.exists() }.map { it.absolutePath },
                "absent" to spec.pmdRuleSetFiles.files.filterNot { it.exists() }.map { absentEntry(it) },
            ),
        )
    }

    /** A configuration file the export names but that does not exist, with the reason it is left out. */
    private fun absentEntry(file: File): Map<String, Any?> = linkedMapOf(
        "file" to file.absolutePath,
        "reason" to "The file does not exist: the task that produces it did not run or could not produce it " +
            "(for example the check configuration artifact is unavailable).",
    )

    private fun paths(files: FileCollection): List<String> = files.files.map { it.absolutePath }
}
