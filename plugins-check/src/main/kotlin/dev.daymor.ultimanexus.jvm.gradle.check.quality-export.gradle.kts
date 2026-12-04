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

import com.github.spotbugs.snom.SpotBugsExtension
import com.github.spotbugs.snom.SpotBugsTask
import dev.daymor.ultimanexus.jvm.gradle.task.ExportProjectQualityToolsTask
import dev.daymor.ultimanexus.jvm.gradle.task.ExportQualityToolsTask
import dev.daymor.ultimanexus.jvm.gradle.util.JavacArguments
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectLayout
import dev.daymor.ultimanexus.jvm.gradle.util.QualityExportFilter
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Usage
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.api.plugins.quality.CheckstyleExtension
import org.gradle.api.plugins.quality.Pmd
import org.gradle.api.plugins.quality.PmdExtension
import org.gradle.api.tasks.compile.JavaCompile

/**
 * Convention plugin that exports how this build runs its static analysis tools and compiles its sources.
 *
 * The root project gets one task, `exportQualityTools`, that writes a single schema-versioned JSON file with,
 * for every project that has the Java plugin, the Checkstyle, PMD and SpotBugs versions, tool classpaths and
 * configuration files, and per source set the source and class directories, the compile and annotation
 * processor classpaths and the javac options. An editor or launcher can read the file to run Checkstyle, PMD
 * and javac on a few files without starting Gradle.
 *
 * Isolated Projects: the plugin has a per-project part and a root part, and no project touches another one.
 * Every Java project registers `exportProjectQualityTools` and publishes its fragment through the outgoing
 * configuration `qualityToolsFragmentsElements`. The root project (apply the plugin there too; the
 * `gradle-project-root` bundle does) registers `exportQualityTools` and resolves the fragments of the candidate
 * projects through a lenient view: the projects the settings publish (`ProjectLayout`: the project-structure
 * plugin's exact list, or its directory scan when the settings do not use it), or the explicit
 * `qualityExport.projects` list.
 *
 * Applied by the check bundle; it can also be applied on its own:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.check.quality-export")
 * }
 * ```
 *
 * The output file defaults to `build/quality-tools/tools.json` of the root project and is configured with the
 * Gradle property `qualityExport.outputFile` (absolute, or relative to the root project directory). The
 * property `qualityExport.projects` (comma separated project paths, default all) limits the export to those
 * projects. The export compiles nothing: file collections are resolved without the tasks that build them.
 */
val aggregateTaskName = "exportQualityTools"
val projectTaskName = "exportProjectQualityTools"
val outputFileProperty = "qualityExport.outputFile"
val defaultOutputFile = "quality-tools/tools.json"
val projectsProperty = "qualityExport.projects"
val taskGroup = "verification"
val projectFilter: Set<String>? = QualityExportFilter.parse(providers.gradleProperty(projectsProperty).orNull)

val fragmentsConfigurationName = "qualityToolsFragments"
val fragmentsUsage = "dev.daymor.ultimanexus.quality-tools-fragments"

if (path == ":") {
    val fragmentConfiguration: Configuration = configurations.create(fragmentsConfigurationName) {
        isCanBeConsumed = false
        isCanBeResolved = true
        description = "The quality tools fragments published by the Java projects."
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(fragmentsUsage))
    }
    val candidates: Set<String> = projectFilter ?: (setOf(":") + ProjectLayout.includedProjects(project).keys)
    candidates.forEach { candidate ->
        dependencies.add(fragmentsConfigurationName, dependencyFactory.createProjectDependency(candidate))
    }

    val configuredOutput: String? = providers.gradleProperty(outputFileProperty).orNull
    tasks.register<ExportQualityToolsTask>(aggregateTaskName) {
        group = taskGroup
        description = "Writes the Checkstyle, PMD, SpotBugs and javac setup of every Java project to one JSON file."
        rootDirectory.set(layout.projectDirectory.asFile.absolutePath)
        fragments.from(
            fragmentConfiguration.incoming.artifactView { isLenient = true }.files.filter { it.extension == "json" }
        )
        if (configuredOutput != null) {
            outputFile.convention(layout.projectDirectory.file(configuredOutput))
        } else {
            outputFile.convention(layout.buildDirectory.file(defaultOutputFile))
        }
    }
}

fun capitalized(text: String): String = text.replaceFirstChar { it.uppercase() }

/** The task of a tool for the main source set, or else the first one of its kind, if the project has any. */
fun toolTaskName(prefix: String, names: Set<String>): String? =
    names.firstOrNull { it == prefix + "Main" }
        ?: names.sorted().firstOrNull { it.length > prefix.length && it.startsWith(prefix) && it[prefix.length].isUpperCase() }

plugins.withId("java") {
    val projectExport: TaskProvider<ExportProjectQualityToolsTask> =
        tasks.register<ExportProjectQualityToolsTask>(projectTaskName) {
            group = taskGroup
            description = "Writes this project's Checkstyle, PMD, SpotBugs and javac setup to a JSON fragment."
            projectPath.set(project.path)
            projectDirectory.set(project.projectDir.absolutePath)
            buildDirectory.set(layout.buildDirectory.map { it.asFile.absolutePath })
            outputFile.convention(layout.buildDirectory.file("quality-tools/project.json"))
            configDirectory.convention(layout.buildDirectory.dir("quality-tools/config"))
        }

    configurations.create("qualityToolsFragmentsElements") {
        isCanBeConsumed = true
        isCanBeResolved = false
        description = "The quality tools fragment of this project."
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(fragmentsUsage))
        outgoing.artifact(projectExport.flatMap { it.outputFile })
    }

    afterEvaluate {
        val export = projectExport.get()
        val taskNames = tasks.names
        export.dependsOn(listOf("extractCheckstyleDefaults", "mergePmdFilter", "mergeSpotBugsFilter").filter { it in taskNames })
        val javaExtension = extensions.getByType<JavaPluginExtension>()

        val mainSourceSet = javaExtension.sourceSets.findByName("main")
        if (mainSourceSet != null) {
            export.mainClassesDirs.from(provider { mainSourceSet.output.classesDirs.files })
            if (mainSourceSet.compileJavaTaskName in taskNames) {
                export.mustRunAfter(mainSourceSet.compileJavaTaskName)
            }
        }

        val checkstyleName = toolTaskName("checkstyle", taskNames)
        if (pluginManager.hasPlugin("checkstyle") && checkstyleName != null) {
            val task = tasks.named<Checkstyle>(checkstyleName).get()
            val extension = extensions.getByType<CheckstyleExtension>()
            export.checkstyle.enabled.set(true)
            export.checkstyle.version.set(extension.toolVersion)
            export.checkstyle.classpath.from(task.checkstyleClasspath)
            export.checkstyle.configText.set(provider { task.config?.let { runCatching { it.asString() }.getOrNull() } })
            export.checkstyle.configProperties.set(
                task.configProperties.orEmpty().mapValues { it.value.toString() }
            )
            export.checkstyle.settings.put("maxWarnings", task.maxWarnings.toString())
            export.checkstyle.settings.put("maxErrors", task.maxErrors.toString())
            task.configDirectory.orNull?.let { export.checkstyle.settings.put("configDirectory", it.asFile.absolutePath) }
        }

        val pmdName = toolTaskName("pmd", taskNames)
        if (pluginManager.hasPlugin("pmd") && pmdName != null) {
            val task = tasks.named<Pmd>(pmdName).get()
            val extension = extensions.getByType<PmdExtension>()
            export.pmd.enabled.set(true)
            export.pmd.version.set(extension.toolVersion)
            export.pmd.classpath.from(task.pmdClasspath)
            export.pmd.configFiles.from(task.ruleSetFiles)
            export.pmd.settings.put("ruleSets", task.ruleSets.joinToString(","))
        }

        val spotbugsName = toolTaskName("spotbugs", taskNames)
        if (pluginManager.hasPlugin("com.github.spotbugs") && spotbugsName != null) {
            val task = tasks.named<SpotBugsTask>(spotbugsName).get()
            val extension = extensions.getByType<SpotBugsExtension>()
            export.spotbugs.enabled.set(true)
            export.spotbugs.version.set(extension.toolVersion)
            export.spotbugs.classpath.from(task.spotbugsClasspath)
            export.spotbugs.extraClasspath.from(task.pluginJarFiles)
            task.excludeFilter.orNull?.let { export.spotbugs.configFiles.from(it) }
            task.effort.orNull?.let { export.spotbugs.settings.put("effort", it.name) }
            task.reportLevel.orNull?.let { export.spotbugs.settings.put("reportLevel", it.name) }
        }

        javaExtension.sourceSets.forEach { sourceSet ->
            val compile = taskNames.firstOrNull { it == sourceSet.compileJavaTaskName }
                ?.let { tasks.named<JavaCompile>(it).get() }
            val spec = export.sourceSets.create(sourceSet.name)
            spec.javaSourceDirs.set(sourceSet.java.srcDirs.map { it.absolutePath })
            spec.resourceDirs.set(sourceSet.resources.srcDirs.map { it.absolutePath })
            spec.classesDirs.set(sourceSet.output.classesDirs.files.map { it.absolutePath })
            spec.compileClasspath.set(
                provider { runCatching { sourceSet.compileClasspath.files.map { it.absolutePath } }.getOrDefault(emptyList()) }
            )
            spec.runtimeClasspath.set(
                provider { runCatching { sourceSet.runtimeClasspath.files.map { it.absolutePath } }.getOrDefault(emptyList()) }
            )
            spec.annotationProcessorPath.set(
                provider { runCatching { sourceSet.annotationProcessorPath.files.map { it.absolutePath } }.getOrDefault(emptyList()) }
            )
            javaExtension.toolchain.languageVersion.orNull?.let { spec.toolchainLanguageVersion.set(it.toString()) }

            if (compile != null) {
                val options = compile.options
                spec.compilerArgs.set(
                    JavacArguments.effective(
                        compilerArgs = options.compilerArgs.toList(),
                        providerArgs = options.compilerArgumentProviders.flatMap { it.asArguments().toList() },
                        debug = options.isDebug,
                        deprecation = options.isDeprecation,
                        warnings = options.isWarnings,
                    )
                )
                options.encoding?.let { spec.encoding.set(it) }
                options.release.orNull?.let { spec.release.set(it.toString()) }
                compile.sourceCompatibility?.let { spec.sourceCompatibility.set(it) }
                compile.targetCompatibility?.let { spec.targetCompatibility.set(it) }
                options.generatedSourceOutputDirectory.orNull
                    ?.let { spec.generatedSourcesDir.set(it.asFile.absolutePath) }
            }

            val pmdTaskName = "pmd" + capitalized(sourceSet.name)
            if (export.pmd.enabled.getOrElse(false) && pmdTaskName in taskNames) {
                spec.pmdRuleSetFiles.from(tasks.named<Pmd>(pmdTaskName).get().ruleSetFiles)
            }
        }
    }
}
