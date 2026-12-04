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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.settings.ProjectLifecycleActions
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectDiscovery

/**
 * Complete settings bundle for Ultima Nexus JVM multi-module projects.
 *
 * This is the all-in-one plugin for multi-module projects. Apply it once
 * in settings.gradle.kts and get everything configured automatically:
 *
 * - Project structure discovery (auto-includes subprojects)
 * - Git pre-commit hooks
 * - Maven Central publishing aggregation
 * - Automatic plugin version resolution
 * - Root project: lifecycle.root, dependencies.root, format-gradle.root, aggregation
 * - Platform projects (auto-detected): version-platform, identity
 * - All other subprojects: Full ultima-nexus bundle (Spring Boot + Lombok + all quality checks)
 *
 * Platform projects are detected by:
 * - Project name: platform, bom, versions, version-platform
 * - Property: projectType=platform in gradle.properties
 * - Build file content: java-platform, version-platform, or bundle.platform
 *
 * Packaging: this plugin lives in the miscellaneous module, next to the project bundles it applies, and that
 * module depends on the settings module. Applying the plugin therefore puts exactly what its per-project
 * callbacks look up by id (`pluginManager.apply(id)` only sees plugins already on the class path) on the settings
 * class path, and only for builds that chose the complete bundle. The settings plugins in the settings module stay
 * free of the analysis, Spring Boot and Kotlin plugins, which would break plugins that look for each other
 * (the analysis plugin and Kotlin) in every other consumer.
 *
 * Usage in settings.gradle.kts:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-jvm-complete") version "latest.release"
 * }
 * ```
 *
 * That's it! No need to configure individual build.gradle.kts files.
 */
apply(plugin = PluginIds.Bundle.ULTIMA_NEXUS_JVM_SETTINGS)

private val depth = settings.providers.gradleProperty(PropertyKeys.Build.PROJECT_STRUCTURE_DEPTH)
    .orElse(Defaults.PROJECT_STRUCTURE_DEPTH.toString())
    .get()
    .toInt()

private val platformProjectPaths: Set<String> = ProjectDiscovery.directories(
    providers,
    layout.rootDirectory,
    depth,
    marker = "build.gradle.kts",
    platformOnly = true
).map { ":${it.substringAfterLast(java.io.File.separatorChar)}" }.toSet()

gradle.lifecycle.beforeProject(
    ProjectLifecycleActions.ApplyBundles(
        rootPlugin = PluginIds.Bundle.GRADLE_PROJECT_ROOT,
        platformPlugin = PluginIds.Bundle.PLATFORM,
        defaultPlugin = PluginIds.Bundle.ULTIMA_NEXUS_JVM_APPLICATION,
        platformPaths = java.util.LinkedHashSet(platformProjectPaths)
    )
)
