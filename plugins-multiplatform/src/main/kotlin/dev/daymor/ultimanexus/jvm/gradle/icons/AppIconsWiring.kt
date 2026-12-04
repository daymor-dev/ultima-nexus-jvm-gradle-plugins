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

package dev.daymor.ultimanexus.jvm.gradle.icons

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider

/**
 * Registers the icon-generation task of a platform, from the `ultimaNexusJvm.icons.*` properties.
 *
 * Shared by the Android, web and desktop application plugins, which each call it for their own platform. Nothing is
 * registered unless `ultimaNexusJvm.icons.source` is set, so a build that keeps its hand-made icons pays for nothing,
 * and the Batik dependency is declared only then.
 */
object AppIconsWiring {

    /** The configuration holding the Batik jars; resolved only when an icon task runs. */
    const val RASTERISER_CONFIGURATION: String = "ultimaNexusIconRasteriser"

    private const val DECLARATION_CONFIGURATION = "ultimaNexusIconRasteriserDeclaration"

    /** The default background: white, the one colour that is wrong for nobody and visible to everybody. */
    const val DEFAULT_BACKGROUND: String = "#FFFFFF"

    /**
     * Reports whether the build asked for generated icons.
     *
     * @param project the project.
     * @return true when `ultimaNexusJvm.icons.source` is set.
     */
    fun requested(project: Project): Boolean = !project.findPropertyOrNull(PropertyKeys.Icons.SOURCE).isNullOrBlank()

    /**
     * Registers the task for a platform.
     *
     * @param project the application project.
     * @param platform the platform whose set to generate.
     * @param fallbackName the application name used when `ultimaNexusJvm.icons.name` is unset.
     * @return the task, or `null` when icons were not requested.
     * @throws IllegalArgumentException for an invalid colour, before any task runs.
     */
    fun register(project: Project, platform: IconPlatform, fallbackName: String): TaskProvider<GenerateAppIconsTask>? {
        val sourcePath = project.findPropertyOrNull(PropertyKeys.Icons.SOURCE)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val background = project.findPropertyOrNull(PropertyKeys.Icons.BACKGROUND_COLOR) ?: DEFAULT_BACKGROUND
        val theme = project.findPropertyOrNull(PropertyKeys.Icons.THEME_COLOR) ?: background

        HexColor.parse(background, PropertyKeys.Icons.BACKGROUND_COLOR)
        HexColor.parse(theme, PropertyKeys.Icons.THEME_COLOR)

        val rasteriser = rasteriserConfiguration(project)
        val applicationName = project.findPropertyOrNull(PropertyKeys.Icons.NAME)?.takeIf { it.isNotBlank() } ?: fallbackName
        val taskName = "generate${platform.name.lowercase().replaceFirstChar { it.uppercase() }}Icons"

        val foreground = optionalFile(project, PropertyKeys.Icons.FOREGROUND_SOURCE)
        val monochrome = optionalFile(project, PropertyKeys.Icons.MONOCHROME_SOURCE)
        val backgroundImage = optionalFile(project, PropertyKeys.Icons.BACKGROUND_SOURCE)
        val shortName = project.findPropertyOrNull(PropertyKeys.Icons.SHORT_NAME)?.takeIf { it.isNotBlank() }

        ManifestNames.of(applicationName, shortName)
        val sourceFile = project.layout.projectDirectory.file(sourcePath)
        val output = project.layout.buildDirectory.dir("generated/icons/${platform.directoryName}")

        return project.tasks.register(taskName, GenerateAppIconsTask::class.java) {
            this.group = Defaults.TaskGroup.BUILD
            this.description = "Generates the ${platform.name.lowercase()} icon set from ${PropertyKeys.Icons.SOURCE}."
            this.platform.set(platform)
            this.source.set(sourceFile)
            foreground?.let { this.foregroundSource.set(it) }
            monochrome?.let { this.monochromeSource.set(it) }
            backgroundImage?.let { this.backgroundSource.set(it) }
            this.shortName.set(shortName)
            this.backgroundColor.set(background)
            this.themeColor.set(theme)
            this.applicationName.set(applicationName)
            this.rasteriserClasspath.from(rasteriser)
            this.outputDirectory.set(output)
        }
    }

    private fun optionalFile(project: Project, key: String) =
        project.findPropertyOrNull(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { project.layout.projectDirectory.file(it) }

    private fun rasteriserConfiguration(project: Project) =
        project.configurations.findByName(RASTERISER_CONFIGURATION) ?: run {
            val declared = project.configurations.dependencyScope(DECLARATION_CONFIGURATION).get()
            val catalog = getLibsCatalogOrNull(project)
            val batik: Any = catalog?.let { getLibraryOrNull(it, CatalogLibrary.BATIK_TRANSCODER) } ?: Fallbacks.BATIK_TRANSCODER

            project.dependencies.add(declared.name, batik)
            project.configurations.resolvable(RASTERISER_CONFIGURATION) { extendsFrom(declared) }.get()
        }
}
