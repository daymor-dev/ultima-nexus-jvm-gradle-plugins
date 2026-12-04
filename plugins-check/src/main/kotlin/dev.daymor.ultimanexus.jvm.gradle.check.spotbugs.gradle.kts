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

import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import com.github.spotbugs.snom.SpotBugsTask
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.createCheckConfiguration
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.readFromJarOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.CheckJarResolution
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.QualityConfigGuard
import dev.daymor.ultimanexus.jvm.gradle.util.QualityLifecycle
import dev.daymor.ultimanexus.jvm.gradle.util.QualityReportWiring
import dev.daymor.ultimanexus.jvm.gradle.util.QualitySourceSets
import dev.daymor.ultimanexus.jvm.gradle.util.SpotBugsAnnotationAdvice
import dev.daymor.ultimanexus.jvm.gradle.util.SpotBugsFilterMerger
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.TaskConfigUtils.configureAllCheckTasksWithJavaPlugin
import org.gradle.api.artifacts.Configuration
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.jvm.tasks.Jar

/**
 * Convention plugin for SpotBugs static analysis.
 *
 * Configuration via spotbugsConfig extension:
 * ```kotlin
 * spotbugsConfig {
 *     ignoreFailures = false
 *     showStackTraces = true
 *     showProgress = false
 *     effort = "MAX"
 *     reportLevel = "LOW"
 *     excludeFilterFile = "config/spotbugs/exclude-filter.xml"
 *     useAuxClasspath = true
 * }
 * ```
 *
 * Or via gradle.properties:
 * ```properties
 * spotbugs.ignoreFailures = false
 * spotbugs.showStackTraces = true
 * spotbugs.showProgress = false
 * spotbugs.effort = MAX
 * spotbugs.reportLevel = LOW
 * spotbugs.excludeFilterFile = config/spotbugs/exclude-filter.xml
 * spotbugs.useAuxClasspath = true
 * spotbugs.additionalSourceSets = integrationTest,functionalTest
 * ```
 *
 * SpotBugs analyses the `main` source set only; the tasks of every other source set are disabled unless
 * `spotbugs.additionalSourceSets` lists the source set. When `qualityCheck` or `qualityGate` is requested the
 * tool reports without failing its own task and `qualityReport` fails the build with the merged result.
 */
plugins {
    java
    id("com.github.spotbugs")
    id("dev.daymor.ultimanexus.jvm.gradle.base.lifecycle")
}

interface SpotbugsConfigExtension {
    val ignoreFailures: Property<Boolean>
    val showStackTraces: Property<Boolean>
    val showProgress: Property<Boolean>
    val effort: Property<String>
    val reportLevel: Property<String>
    val excludeFilterFile: Property<String>
    val useAuxClasspath: Property<Boolean>
}

val spotbugsConfig = extensions.create<SpotbugsConfigExtension>("spotbugsConfig")

spotbugsConfig.ignoreFailures.conventionFromProperty(project, PropertyKeys.SpotBugs.IGNORE_FAILURES, false)
spotbugsConfig.showStackTraces.conventionFromProperty(project, PropertyKeys.SpotBugs.SHOW_STACK_TRACES, true)
spotbugsConfig.showProgress.conventionFromProperty(project, PropertyKeys.SpotBugs.SHOW_PROGRESS, false)
spotbugsConfig.effort.convention(project.findPropertyOrNull(PropertyKeys.SpotBugs.EFFORT) ?: Defaults.SPOTBUGS_EFFORT)
spotbugsConfig.reportLevel.convention(project.findPropertyOrNull(PropertyKeys.SpotBugs.REPORT_LEVEL) ?: Defaults.SPOTBUGS_REPORT_LEVEL)
spotbugsConfig.excludeFilterFile.conventionFromProperty(project, PropertyKeys.SpotBugs.EXCLUDE_FILTER_FILE)
spotbugsConfig.useAuxClasspath.conventionFromProperty(project, PropertyKeys.SpotBugs.USE_AUX_CLASSPATH, false)

val libs: VersionCatalog? = getLibsCatalogOrNull(project)

val checkArtifactConfig: Configuration by lazy {
    createCheckConfiguration(Defaults.ConfigurationName.SPOTBUGS_CHECK_ARTIFACT, libs)
}

val checkResolution: CheckJarResolution by lazy {
    CheckJarResolution.of(checkArtifactConfig)
}

val checkJarFile: File? by lazy {
    checkResolution.jar
}

val additionalSourceSets: Set<String> =
    QualitySourceSets.parseList(project.findPropertyOrNull(PropertyKeys.SpotBugs.ADDITIONAL_SOURCE_SETS))

val allowGenericDefaults: Boolean =
    project.findPropertyOrNull(PropertyKeys.QualityCheck.ALLOW_GENERIC_DEFAULTS)?.toBoolean() ?: false

val configGuardMessage: String? by lazy {
    val customFilter = spotbugsConfig.excludeFilterFile.orNull
    customFilter?.let {
        QualityConfigGuard.missingCustomFile("SpotBugs", PropertyKeys.SpotBugs.EXCLUDE_FILTER_FILE, file(it))
    } ?: QualityConfigGuard.genericFallback(
        tool = "SpotBugs",
        hasCustomConfig = customFilter != null,
        artifactResolved = checkJarFile != null,
        resolutionFailure = checkResolution.failure,
        allowGenericDefaults = allowGenericDefaults,
    )
}

val baseFilterXml: String? by lazy {
    val customExcludeFilterFile = spotbugsConfig.excludeFilterFile.orNull
    when {
        customExcludeFilterFile != null ->
            file(customExcludeFilterFile).takeIf { it.exists() }?.readText(Charsets.UTF_8)
        checkJarFile != null -> readFromJarOrNull(checkJarFile!!, "spotbugs-filter.xml")
        else -> null
    }
}

val generatedFilterDir: Provider<Directory> =
    layout.buildDirectory.dir("classes/java/main/META-INF/spotbugs-filters")

val mergedFilterFile: Provider<RegularFile> =
    layout.buildDirectory.file("spotbugs/merged-exclude-filter.xml")

val mergeSpotBugsFilter = tasks.register("mergeSpotBugsFilter") {
    group = Defaults.TaskGroup.VERIFICATION_OTHER
    description = "Merges the base SpotBugs filter with annotation-processor-generated filter fragments."
    mustRunAfter(tasks.named("compileJava"))

    val baseXml: String? = baseFilterXml
    val generatedDir: File = generatedFilterDir.get().asFile
    val mergedOut: File = mergedFilterFile.get().asFile

    inputs.property("baseFilter", baseXml).optional(true)
    inputs.files(project.fileTree(generatedDir) { include("*.xml") })
        .withPropertyName("generatedFilters")
        .optional()
    outputs.file(mergedOut).withPropertyName("mergedFilter")

    doLast {
        val fragments: List<String> = if (generatedDir.isDirectory) {
            generatedDir.walkTopDown()
                .filter { it.isFile && it.extension == "xml" }
                .sortedBy { it.absolutePath }
                .map { it.readText(Charsets.UTF_8) }
                .toList()
        } else {
            emptyList()
        }
        val merged = SpotBugsFilterMerger.merge(baseXml, fragments)
        mergedOut.parentFile.mkdirs()
        mergedOut.writeText(merged, Charsets.UTF_8)
    }
}

spotbugs {
    ignoreFailures = spotbugsConfig.ignoreFailures.get() ||
        QualityLifecycle.isRequested(gradle.startParameter.taskNames)
    showStackTraces = spotbugsConfig.showStackTraces.get()
    showProgress = spotbugsConfig.showProgress.get()
    effort = Effort.valueOf(spotbugsConfig.effort.get().uppercase())
    reportLevel = Confidence.valueOf(spotbugsConfig.reportLevel.get().uppercase())

    if (baseFilterXml != null) {
        excludeFilter = mergedFilterFile.get().asFile
    }
}

tasks.withType<SpotBugsTask> {
    group = Defaults.TaskGroup.VERIFICATION_OTHER
    reports.create("html") { required = true }
    reports.create("xml") { required = true }
    mustRunAfter(tasks.withType<Pmd>())
    dependsOn(mergeSpotBugsFilter, tasks.named("compileJava"))
}

tasks.withType<SpotBugsTask>().configureEach {
    if (!QualitySourceSets.spotBugsTaskEnabled(name, additionalSourceSets)) {
        enabled = false
    }
    configGuardMessage?.let { doFirst(QualityConfigGuard.failFirst(it)) }
}

val qualityReport = QualityReportWiring.register(project)

if (QualityLifecycle.runsSpotBugs(gradle.startParameter.taskNames)) {
    qualityReport.configure {
        spotBugsReports.from(
            provider {
                tasks.withType<SpotBugsTask>()
                    .filter { QualitySourceSets.spotBugsTaskEnabled(it.name, additionalSourceSets) }
                    .map { it.reports.getByName("xml").outputLocation.get().asFile }
            }
        )
        mustRunAfter(tasks.withType<SpotBugsTask>())
    }
}

tasks.withType<Jar>().configureEach {
    exclude("META-INF/spotbugs-filters/**")
}

if (spotbugsConfig.useAuxClasspath.get()) {
    val javaExtension = project.the<JavaPluginExtension>()
    tasks.withType<SpotBugsTask>().configureEach {
        val sourceSetName = name.removePrefix("spotbugs")
            .replaceFirstChar { it.lowercase() }
        val sourceSet = javaExtension.sourceSets.findByName(sourceSetName)
            ?: javaExtension.sourceSets.getByName("main")
        auxClassPaths.from(sourceSet.runtimeClasspath)
        auxClassPaths.from(sourceSet.compileClasspath)
    }
}

project.configureAllCheckTasksWithJavaPlugin<SpotBugsTask>()

/**
 * Reports whether this module's own sources carry `@SuppressFBWarnings`,
 * and so whether its published classes will reference it.
 */
plugins.withId(PluginIds.Check.DEPENDENCIES) {
    SpotBugsAnnotationAdvice.allowApi(extensions.findByName("dependencyAnalysis"))
}

fun carriesSpotBugsAnnotation(): Boolean {

    val mainJava = project.file("src/main/java")

    return mainJava.isDirectory &&
        mainJava.walkTopDown()
            .any { it.isFile && it.extension == "java" && it.readText().contains("SuppressFBWarnings") }
}

val spotbugsAnnotations: String = "spotbugs-annotations"

libs?.let { catalog ->
    getLibraryOrNull(catalog, spotbugsAnnotations)?.let { spotbugsLib ->
        dependencies {
            compileOnly(spotbugsLib)
            testCompileOnly(spotbugsLib)
            plugins.withId("maven-publish") {
                if (carriesSpotBugsAnnotation()) {
                    add(Defaults.DependencyScope.API, spotbugsLib)
                }
            }
        }
    }
}
