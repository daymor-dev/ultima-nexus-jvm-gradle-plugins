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
import dev.daymor.ultimanexus.jvm.gradle.desktop.DesktopDistributionFormats
import dev.daymor.ultimanexus.jvm.gradle.desktop.DesktopIcons
import dev.daymor.ultimanexus.jvm.gradle.icons.AppIconsWiring
import dev.daymor.ultimanexus.jvm.gradle.icons.IconPlan
import dev.daymor.ultimanexus.jvm.gradle.icons.IconPlatform
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.desktop.DesktopExtension
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.compose-desktop
 *
 * Turns a module into an installable desktop application. A shared
 * multiplatform module produces a `jar`, which is a library: it has no entry
 * point, no bundled runtime and no installer, so nothing it contains can be
 * installed on a machine. This plugin supplies the application half, so a module
 * that depends on the shared one produces an `msi`, `dmg` or `deb`.
 *
 * It is a self-contained convention plugin with no dependency on any particular
 * framework or set of modules — it wires only the Compose tooling, so it works
 * on any Compose Multiplatform application.
 *
 * What it does:
 *   - Applies the Kotlin JVM and Compose Multiplatform plugins, so the module has a source set to
 *     declare the shared client against.
 *   - Configures
 *     `compose.desktop.application` from
 *     `ultimaNexusJvm.desktop.mainClass` (**required** — a `fun main` in
 *     `dev/example/Main.kt` compiles to `dev.example.MainKt`), `…packageName`
 *     (the project name),
 *     `…packageVersion`, `…description`, `…vendor`, `…copyright`, `…modules` and
 *     `…includeAllModules`.
 *   - **Resolves the installer formats to what this machine can actually build.**
 *     jpackage cannot cross-compile, so the default asks for the host's formats
 *     rather than a fixed list; naming a format the host cannot produce fails
 *     configuration with a message that says so, instead of failing inside
 *     jpackage minutes later.
 *   - **Sets the installer icon per platform** from `ultimaNexusJvm.desktop.icon.linux`
 *     (`png`), `…icon.macos` (`icns`) and `…icon.windows` (`ico`), or from
 *     `…icon.directory` holding `icon.png`, `icon.icns` and `icon.ico`; paths are relative to the
 *     project. Without one the installer carries the JDK's default icon.
 *   - Pins the JVM toolchain (`…jvmToolchain`), since jpackage needs 17 or later.
 *
 * Packaging needs a JDK with jpackage, which every distribution from 17 onwards
 * includes.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.compose-desktop")
 * }
 *
 * dependencies {
 *     implementation(projects.sharedClient)
 * }
 * ```
 */

plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    id("dev.daymor.ultimanexus.jvm.gradle.base.repositories")
}

val configuredFormats = project.findPropertyOrNull(PropertyKeys.DesktopApp.TARGET_FORMATS)
    ?: Defaults.DesktopApp.DEFAULT_TARGET_FORMATS

val osName: String = System.getProperty("os.name") ?: ""

val formatNames = DesktopDistributionFormats.resolve(configuredFormats, osName)

formatNames.forEach { format ->

    require(DesktopDistributionFormats.isBuildableOn(format, osName)) {
        "Cannot build the '$format' installer on $osName — jpackage does not cross-compile. " +
            "Build it on that platform, or set ${PropertyKeys.DesktopApp.TARGET_FORMATS} to " +
            "'${DesktopDistributionFormats.CURRENT_OS}' to build only what this machine supports."
    }
}

val icons = DesktopIcons.resolve(layout.projectDirectory.asFile) { key -> project.findPropertyOrNull(key) }

val generatedIcons = AppIconsWiring.register(project, IconPlatform.DESKTOP, project.name)

val resolvedFormats = formatNames.map { name -> TargetFormat.valueOf(name) }

extensions.configure<ComposeExtension> {
    extensions.configure<DesktopExtension> {
        application {
            mainClass = requireNotNull(project.findPropertyOrNull(PropertyKeys.DesktopApp.MAIN_CLASS)) {
                "Set ${PropertyKeys.DesktopApp.MAIN_CLASS} to the application's entry point. A Kotlin " +
                    "`fun main` in `dev/example/Main.kt` compiles to 'dev.example.MainKt'."
            }

            jvmArgs += "--enable-native-access=ALL-UNNAMED"

            nativeDistributions {
                targetFormats(*resolvedFormats.toTypedArray())

                packageName = project.findPropertyOrNull(PropertyKeys.DesktopApp.PACKAGE_NAME)
                    ?: project.name

                packageVersion = project.findPropertyOrNull(PropertyKeys.DesktopApp.PACKAGE_VERSION)
                    ?: Defaults.DesktopApp.DEFAULT_PACKAGE_VERSION

                project.findPropertyOrNull(PropertyKeys.DesktopApp.DESCRIPTION)?.let { description = it }
                project.findPropertyOrNull(PropertyKeys.DesktopApp.VENDOR)?.let { vendor = it }
                project.findPropertyOrNull(PropertyKeys.DesktopApp.COPYRIGHT)?.let { copyright = it }

                if (icons.linux != null) {
                    linux { iconFile.set(icons.linux) }
                } else if (generatedIcons != null) {
                    linux { iconFile.set(generatedIcons.flatMap { task -> task.outputDirectory.file(IconPlan.DESKTOP_PNG_PATH) }) }
                }
                if (icons.macos != null) {
                    macOS { iconFile.set(icons.macos) }
                } else if (generatedIcons != null) {
                    macOS { iconFile.set(generatedIcons.flatMap { task -> task.outputDirectory.file(IconPlan.DESKTOP_ICNS_PATH) }) }
                }
                if (icons.windows != null) {
                    windows { iconFile.set(icons.windows) }
                } else if (generatedIcons != null) {
                    windows { iconFile.set(generatedIcons.flatMap { task -> task.outputDirectory.file(IconPlan.DESKTOP_ICO_PATH) }) }
                }

                includeAllModules =
                    project.findPropertyOrNull(PropertyKeys.DesktopApp.INCLUDE_ALL_MODULES)?.toBoolean()
                        ?: Defaults.DesktopApp.DEFAULT_INCLUDE_ALL_MODULES

                project.findPropertyOrNull(PropertyKeys.DesktopApp.MODULES)
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.forEach { modules(it) }
            }
        }
    }
}

val toolchainVersion = project.findPropertyOrNull(PropertyKeys.DesktopApp.JVM_TOOLCHAIN)?.toInt()
    ?: Defaults.DesktopApp.DEFAULT_JVM_TOOLCHAIN

kotlin {
    jvmToolchain(toolchainVersion)
}

logger.info("Desktop application '{}' will package {}", project.name, formatNames)
