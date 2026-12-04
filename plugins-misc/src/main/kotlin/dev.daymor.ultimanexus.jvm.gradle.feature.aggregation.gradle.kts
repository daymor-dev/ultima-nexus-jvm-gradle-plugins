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


import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectLayout

/**
 * Aggregation plugin for multi-module projects.
 * Aggregates reports and metrics from subprojects into a single location.
 *
 * Discovers the subprojects the way the project-structure settings plugin includes them (directories with a
 * build file within `projectStructureDepth`, minus `projectStructureExclusions`) and which report plugins they
 * use. It never reads another project's model, so it works under Isolated Projects. Which subprojects are JVM
 * components is decided by variant-aware dependency resolution (see below), not by a guess.
 *
 * Report plugins are only applied if subprojects use the corresponding plugin.
 * This is determined by scanning subproject build files for report or
 * bundle plugin references.
 *
 * Included plugins (always):
 *   - java
 *   - dev.daymor.ultimanexus.jvm.gradle.base.lifecycle
 *
 * Included plugins (conditional - per-plugin detection):
 *   - dev.daymor.ultimanexus.jvm.gradle.report.code-coverage (if code-coverage used)
 *   - dev.daymor.ultimanexus.jvm.gradle.report.test (if test report used)
 *   - dev.daymor.ultimanexus.jvm.gradle.report.sbom (if sbom used)
 *   - dev.daymor.ultimanexus.jvm.gradle.report.plugin-analysis (if plugin-analysis used)
 *
 * Usage:
 *   plugins {
 *       id("dev.daymor.ultimanexus.jvm.gradle.feature.aggregation")
 *   }
 */
plugins {
    java
    id("dev.daymor.ultimanexus.jvm.gradle.base.lifecycle")
}

private val COMPLETE_BUNDLES = listOf(
    "bundle.report",
    "bundle.java-complete",
    "bundle.spring-boot-complete",
    "bundle.ultima-nexus-jvm"
)

data class ReportPluginConfig(
    val pluginId: String,
    val patterns: List<String>
)

private val reportPlugins = listOf(
    ReportPluginConfig(
        PluginIds.Report.CODE_COVERAGE,
        listOf("report.code-coverage") + COMPLETE_BUNDLES
    ),
    ReportPluginConfig(
        PluginIds.Report.TEST,
        listOf("report.test") + COMPLETE_BUNDLES
    ),
    ReportPluginConfig(
        PluginIds.Report.SBOM,
        listOf("report.sbom") + COMPLETE_BUNDLES
    ),
    ReportPluginConfig(
        PluginIds.Report.PLUGIN_ANALYSIS,
        listOf("report.plugin-analysis", "bundle.report")
    )
)

val includedProjects = ProjectLayout.includedProjects(project)
val candidateDirectories = includedProjects.values.toList()

val buildContents = candidateDirectories
    .map { providers.fileContents(layout.projectDirectory.file("$it/build.gradle.kts")).asText.getOrElse("") }
    .filter { it.isNotEmpty() }

reportPlugins
    .filter { config ->
        config.patterns.any { pattern ->
            buildContents.any { it.contains(pattern) }
        }
    }
    .forEach { apply(plugin = it.pluginId) }

val jvmCandidates = configurations.create("aggregationJvmCandidates") {
    description = "Every included project, resolved by JVM variant to learn which ones are JVM components"
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
    }
}
includedProjects.keys.sorted().forEach {
    jvmCandidates.dependencies.add(dependencyFactory.createProjectDependency(it))
}

val jvmComponents: Provider<List<Dependency>> = jvmCandidates.incoming.resolutionResult.rootComponent.map { root ->
    root.dependencies
        .filterIsInstance<ResolvedDependencyResult>()
        .map { (it.selected.id as ProjectComponentIdentifier).projectPath }
        .sorted()
        .map { dependencyFactory.createProjectDependency(it) }
}
configurations.getByName("internal").dependencies.addAllLater(jvmComponents)
