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
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.settings.ProjectLifecycleActions
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectDiscovery

/**
 * Settings plugin for Gradle composite build projects (like plugin development).
 * Automatically discovers composite builds, shares version catalog, and loads shared properties.
 *
 * Configuration via gradle.properties:
 *   rootProjectName=my-plugins           # Root project name (required)
 *   compositeBuildPrefix=plugins-        # Prefix for auto-discovery (optional)
 *   sharedGradlePath=../gradle/          # Path to shared gradle folder (default: ../gradle/ for subprojects)
 *   includedBuilds=build-logic,common    # Explicit composite builds for subprojects (optional)
 *
 * Features:
 *   - Auto-discovers composite builds by prefix in root project
 *   - Shares version catalog from gradle/libs.versions.toml
 *   - Loads shared properties from gradle/shared.properties
 *   - Applies org.gradle.* properties as system properties
 *
 * Usage in settings.gradle.kts:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.composite-build") version "latest.release"
 * }
 * ```
 */

fun textOf(path: String) = providers.fileContents(layout.rootDirectory.file(path)).asText

val isRootProject = textOf("gradle/libs.versions.toml").isPresent

val sharedGradlePath = if (isRootProject) {
    "gradle/"
} else {
    providers.gradleProperty(PropertyKeys.Build.SHARED_GRADLE_PATH)
        .orElse(Defaults.SHARED_GRADLE_PATH)
        .get()
}

val sharedPropsText = textOf("${sharedGradlePath}shared.properties")
val sharedProps = java.util.Properties()
if (sharedPropsText.isPresent) {
    sharedProps.load(java.io.StringReader(sharedPropsText.get()))

    sharedProps.forEach { key, value ->
        if (key.toString().startsWith("org.gradle.")) {
            System.setProperty(key.toString(), value.toString())
        }
    }
}

gradle.lifecycle.beforeProject(
    ProjectLifecycleActions.ShareProperties(
        sharedProps.entries
            .map { it.key.toString() to it.value.toString() }
            .filterNot { it.first.startsWith("org.gradle.") }
            .toMap(java.util.LinkedHashMap())
    )
)

dependencyResolutionManagement {
    repositories {
        gradlePluginPortal()
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
    }
    if (!isRootProject) {
        versionCatalogs {
            create("libs") {
                from(files("${sharedGradlePath}libs.versions.toml"))
            }
        }
    }
}

if (!isRootProject) {
    providers.gradleProperty(PropertyKeys.Build.INCLUDED_BUILDS)
        .orNull
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.forEach { includeBuild("../$it") }
}

if (isRootProject) {
    val prefix = providers.gradleProperty(PropertyKeys.Build.COMPOSITE_BUILD_PREFIX).orNull

    ProjectDiscovery.directories(
        providers,
        layout.rootDirectory,
        depth = 1,
        marker = "settings.gradle.kts",
        namePrefix = prefix
    ).forEach { includeBuild(it) }
}

rootProject.name = providers.gradleProperty(PropertyKeys.Identity.ROOT_PROJECT_NAME).get()
