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

import com.diffplug.gradle.spotless.SpotlessApply
import com.diffplug.gradle.spotless.SpotlessCheck
import com.diffplug.gradle.spotless.SpotlessTask
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.createCheckConfiguration
import dev.daymor.ultimanexus.jvm.gradle.util.CheckJarResolution
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectLayout
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.FallbackVersions
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getVersionOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.QualityConfigGuard
import dev.daymor.ultimanexus.jvm.gradle.util.QualityLifecycle
import dev.daymor.ultimanexus.jvm.gradle.util.QualityReportWiring
import dev.daymor.ultimanexus.jvm.gradle.util.TaskConfigUtils.configureAllCheckTasksWithJavaPlugin
import org.gradle.api.artifacts.Configuration

/**
 * Convention plugin for Checkstyle code style verification.
 *
 * Configuration via checkstyleConfig extension:
 * ```kotlin
 * checkstyleConfig {
 *     configFile = "config/checkstyle/checkstyle.xml"
 *     headerFile = "config/checkstyle/header.txt"
 *     suppressionsFile = "config/checkstyle/suppressions.xml"
 *     fileSuppressionsFile = "config/checkstyle/file-suppressions.xml"
 * }
 * ```
 *
 * Or via gradle.properties:
 * ```properties
 * checkstyle.configFile = config/checkstyle/checkstyle.xml
 * checkstyle.headerFile = config/checkstyle/header.txt
 * checkstyle.suppressionsFile = config/checkstyle/suppressions.xml
 * checkstyle.fileSuppressionsFile = config/checkstyle/file-suppressions.xml
 * ```
 *
 * The Checkstyle result cache stays off on purpose: Gradle keeps the cache file at an absolute path under the
 * build directory, which makes the task's cache key machine specific (gradle/gradle issue 13927), and the
 * measured saving is under three seconds per run.
 *
 * When `qualityFast`, `qualityCheck` or `qualityGate` is requested the tool reports without failing its own task
 * and `qualityReport` fails the build with the merged result; run alone the task fails as usual.
 */
plugins {
    checkstyle
    id("dev.daymor.ultimanexus.jvm.gradle.base.lifecycle")
}

interface CheckstyleConfigExtension {
    val configFile: Property<String>
    val headerFile: Property<String>
    val suppressionsFile: Property<String>
    val fileSuppressionsFile: Property<String>
}

val checkstyleConfig = extensions.create<CheckstyleConfigExtension>("checkstyleConfig")

checkstyleConfig.configFile.conventionFromProperty(project, PropertyKeys.Checkstyle.CONFIG_FILE)
checkstyleConfig.headerFile.conventionFromProperty(project, PropertyKeys.Checkstyle.HEADER_FILE)
checkstyleConfig.suppressionsFile.conventionFromProperty(project, PropertyKeys.Checkstyle.SUPPRESSIONS_FILE)
checkstyleConfig.fileSuppressionsFile.conventionFromProperty(project, PropertyKeys.Checkstyle.FILE_SUPPRESSIONS_FILE)

val libs: VersionCatalog? = getLibsCatalogOrNull(project)

val checkArtifactConfig: Configuration by lazy {
    createCheckConfiguration(Defaults.ConfigurationName.CHECKSTYLE_CHECK_ARTIFACT, libs)
}

val checkResolution: CheckJarResolution by lazy {
    CheckJarResolution.of(checkArtifactConfig)
}

val checkJarFile: File? by lazy {
    checkResolution.jar
}

val allowGenericDefaults: Boolean =
    project.findPropertyOrNull(PropertyKeys.QualityCheck.ALLOW_GENERIC_DEFAULTS)?.toBoolean() ?: false

val configGuardMessage: String? by lazy {
    val customFiles = listOf(
        PropertyKeys.Checkstyle.CONFIG_FILE to checkstyleConfig.configFile.orNull,
        PropertyKeys.Checkstyle.HEADER_FILE to checkstyleConfig.headerFile.orNull,
        PropertyKeys.Checkstyle.SUPPRESSIONS_FILE to checkstyleConfig.suppressionsFile.orNull,
        PropertyKeys.Checkstyle.FILE_SUPPRESSIONS_FILE to checkstyleConfig.fileSuppressionsFile.orNull,
    )
    customFiles.firstNotNullOfOrNull { (key, path) ->
        path?.let { QualityConfigGuard.missingCustomFile("Checkstyle", key, ProjectLayout.rootFile(project, it)) }
    } ?: QualityConfigGuard.genericFallback(
        tool = "Checkstyle",
        hasCustomConfig = checkstyleConfig.configFile.isPresent,
        artifactResolved = checkJarFile != null,
        resolutionFailure = checkResolution.failure,
        allowGenericDefaults = allowGenericDefaults,
    )
}

val defaultCheckstyleVersion = FallbackVersions.CHECKSTYLE

val defaultHeaderEntry = "checkstyle-header-default.txt"
val defaultSuppressionsEntry = "checkstyle-suppressions-default.xml"
val defaultFileSuppressionsEntry = "checkstyle-file-suppressions-default.xml"

val extractedDefaultsDir: Provider<Directory> = layout.buildDirectory.dir("checkstyle-defaults")

val extractCheckstyleDefaults = tasks.register<Copy>("extractCheckstyleDefaults") {
    group = Defaults.TaskGroup.VERIFICATION_OTHER
    description = "Extracts the default Checkstyle header and suppression files from the check artefact."
    checkJarFile?.let { jar ->
        from(zipTree(jar)) { include(defaultHeaderEntry, defaultSuppressionsEntry, defaultFileSuppressionsEntry) }
    }
    into(extractedDefaultsDir)
}

/**
 * Resolves one of the ruleset's three required inputs, preferring a project's
 * own file and otherwise the default shipped in the check artefact, which
 * `extractCheckstyleDefaults` extracts before any check runs.
 */
fun resolveCheckstyleInput(configured: String?, conventionalPath: String, jarEntry: String): String {

    if (configured != null) {
        return ProjectLayout.rootFile(project, configured).absolutePath
    }

    val projectFile = ProjectLayout.rootFile(project, conventionalPath)
    if (projectFile.exists()) {
        return projectFile.absolutePath
    }

    if (checkJarFile == null) {
        return projectFile.absolutePath
    }
    return extractedDefaultsDir.get().file(jarEntry).asFile.absolutePath
}

checkstyle {
    toolVersion = libs?.let { getVersionOrNull(it, "checkstyle") } ?: defaultCheckstyleVersion

    val customConfigFile = checkstyleConfig.configFile.orNull
    when {
        customConfigFile != null -> configFile = file(customConfigFile)
        checkJarFile != null -> config =
            resources.text.fromArchiveEntry(checkJarFile!!, "checkstyle.xml")
        else -> {}
    }

    configProperties =
        mapOf(
            "checkstyle.header.file" to resolveCheckstyleInput(
                checkstyleConfig.headerFile.orNull,
                "checkstyle/headerFile.txt",
                defaultHeaderEntry,
            ),
            "checkstyle.suppressions" to resolveCheckstyleInput(
                checkstyleConfig.suppressionsFile.orNull,
                "checkstyle/checkstyle-suppressions.xml",
                defaultSuppressionsEntry,
            ),
            "checkstyle.file.suppressions" to resolveCheckstyleInput(
                checkstyleConfig.fileSuppressionsFile.orNull,
                "checkstyle/checkstyle-file-suppressions.xml",
                defaultFileSuppressionsEntry,
            ),
        )
    isIgnoreFailures = QualityLifecycle.isRequested(gradle.startParameter.taskNames)
    maxErrors = 0
    maxWarnings = 0
}

tasks.withType<Checkstyle> {
    group = Defaults.TaskGroup.VERIFICATION_OTHER
    dependsOn(extractCheckstyleDefaults)
    setSource(source.filter { !it.absolutePath.replace('\\', '/').contains("/build/generated/") })
    configGuardMessage?.let { doFirst(QualityConfigGuard.failFirst(it)) }
    reports {
        xml.required = true
        html.required = true
        sarif.required = true
    }
    mustRunAfter(
        tasks.withType<SpotlessTask>(),
        tasks.withType<SpotlessCheck>(),
        tasks.withType<SpotlessApply>(),
    )
}

val qualityReport = QualityReportWiring.register(project)

qualityReport.configure {
    checkstyleReports.from(provider { tasks.withType<Checkstyle>().map { it.reports.xml.outputLocation.get().asFile } })
    mustRunAfter(tasks.withType<Checkstyle>())
}

project.configureAllCheckTasksWithJavaPlugin<Checkstyle>(addToFast = true)
