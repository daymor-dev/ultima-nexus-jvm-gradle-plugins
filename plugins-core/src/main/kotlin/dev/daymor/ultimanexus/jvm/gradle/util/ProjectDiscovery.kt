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
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import java.io.File
import java.util.Properties
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * File-system discovery for settings plugins, expressed as Gradle [ValueSource]s.
 *
 * A plain `File.walk()` in a settings script is invisible to the configuration cache: the cache entry then
 * neither notices a new project directory nor stays tied to what was read. A value source is re-evaluated
 * whenever a cached entry is loaded and the entry is discarded only when its value differs, so a changed
 * project structure invalidates the cache and an unchanged one reuses it. Results are sorted, so they are
 * stable from run to run.
 */
object ProjectDiscovery {

    private val platformProjectNames = listOf("platform", "bom", "versions", "version-platform")

    private val platformPluginPatterns = listOf(
        "java-platform",
        "feature.version-platform",
        "feature.use-all-catalog-versions",
        "bundle.platform"
    )

    /** Directories (relative to the root, sorted) below [root] that hold [marker], see [DirectoryScan]. */
    fun directories(
        providers: ProviderFactory,
        root: Directory,
        depth: Int,
        marker: String,
        exclusions: List<String> = emptyList(),
        namePrefix: String? = null,
        platformOnly: Boolean = false
    ): List<String> = providers.of(DirectoryScan::class.java) {
        parameters.root.set(root)
        parameters.depth.set(depth)
        parameters.marker.set(marker)
        parameters.exclusions.set(exclusions)
        parameters.platformOnly.set(platformOnly)
        if (namePrefix != null) parameters.namePrefix.set(namePrefix)
    }.get()

    /**
     * The candidate subprojects of the build rooted at [root], found the way the project-structure settings plugin
     * includes them: directories within `projectStructureDepth` that hold a `build.gradle.kts`, minus
     * `projectStructureExclusions`. A root plugin uses this instead of `subprojects`, which Isolated Projects
     * forbids (a project may not enumerate or inspect others); it is a declared configuration cache input.
     * Relative directories, sorted; see [projectPath].
     */
    fun candidateDirectories(providers: ProviderFactory, root: Directory): List<String> {
        val depth = providers.gradleProperty(PropertyKeys.Build.PROJECT_STRUCTURE_DEPTH)
            .orElse(Defaults.PROJECT_STRUCTURE_DEPTH.toString()).get().toInt()
        val exclusions = providers.gradleProperty(PropertyKeys.Build.PROJECT_STRUCTURE_EXCLUSIONS).orNull
            ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: Defaults.PROJECT_STRUCTURE_EXCLUSIONS
        return directories(providers, root, depth, Defaults.BUILD_GRADLE_KTS, exclusions)
    }

    internal val JVM_SOURCE_ROOTS = listOf("src/main/java", "src/main/kotlin", "src/test/java", "src/test/kotlin")

    /**
     * Those of [directories] (relative to [root]) that hold JVM source roots (see [JvmSourceScan]). A root plugin
     * cannot ask another project whether it applies the Java plugin under Isolated Projects; a project without
     * any JVM source directory has nothing to aggregate, which is the practical meaning of "Java-producing".
     */
    fun jvmSourceDirectories(providers: ProviderFactory, root: Directory, directories: List<String>): List<String> =
        providers.of(JvmSourceScan::class.java) {
            parameters.root.set(root)
            parameters.directories.set(directories)
        }.get()

    /** The project path the project-structure plugin gives a [candidateDirectories] entry: `:` plus its last segment. */
    fun projectPath(directory: String): String = ":" + directory.substringAfterLast(File.separatorChar)

    /** True when a build file within [depth] applies one of [patterns], see [BuildFileUsageScan]. */
    fun buildFileMentions(providers: ProviderFactory, root: Directory, depth: Int, patterns: List<String>): Boolean =
        providers.of(BuildFileUsageScan::class.java) {
            parameters.root.set(root)
            parameters.depth.set(depth)
            parameters.patterns.set(patterns)
        }.get()

    internal fun scan(
        root: File,
        depth: Int,
        marker: String,
        exclusions: List<String>,
        namePrefix: String?,
        platformOnly: Boolean
    ): List<String> = root.walk()
        .maxDepth(depth)
        .onEnter { it.isDirectory && !ProjectUtils.isExcluded(it.toRelativeString(root), it.name, exclusions) }
        .filter { dir ->
            dir != root &&
                dir.isDirectory &&
                !ProjectUtils.isExcluded(dir.toRelativeString(root), dir.name, exclusions) &&
                (namePrefix == null || dir.name.startsWith(namePrefix)) &&
                File(dir, marker).exists() &&
                (!platformOnly || isPlatformDirectory(dir))
        }
        .map { it.toRelativeString(root) }
        .sorted()
        .toList()

    internal fun buildFilesMention(root: File, depth: Int, patterns: List<String>): Boolean = root.walk()
        .maxDepth(depth)
        .onEnter { it.isDirectory && !ProjectUtils.isExcluded(it.toRelativeString(root), it.name, emptyList()) }
        .filter { it.isFile && it.name == "build.gradle.kts" }
        .any { file ->
            val content = file.readText()
            patterns.any { content.contains(it) }
        }

    internal fun isPlatformDirectory(dir: File): Boolean {
        if (platformProjectNames.any { dir.name.equals(it, ignoreCase = true) }) return true

        val propsFile = File(dir, "gradle.properties")
        if (propsFile.exists()) {
            val props = Properties().apply { propsFile.inputStream().use { load(it) } }
            if (props.getProperty("projectType")?.equals("platform", ignoreCase = true) == true) return true
        }

        val buildFile = File(dir, "build.gradle.kts")
        return buildFile.exists() && buildFile.readText().let { content -> platformPluginPatterns.any { content.contains(it) } }
    }
}

/** Sorted relative paths of the directories below a root that hold a marker file. */
abstract class DirectoryScan : ValueSource<List<String>, DirectoryScan.Params> {

    interface Params : ValueSourceParameters {
        val root: DirectoryProperty
        val depth: Property<Int>
        val marker: Property<String>
        val exclusions: ListProperty<String>
        val namePrefix: Property<String>
        val platformOnly: Property<Boolean>
    }

    override fun obtain(): List<String> = with(parameters) {
        ProjectDiscovery.scan(
            root.get().asFile,
            depth.get(),
            marker.get(),
            exclusions.getOrElse(emptyList()),
            namePrefix.orNull,
            platformOnly.getOrElse(false)
        )
    }
}

/** Whether any `build.gradle.kts` within a depth mentions one of the given patterns. */
abstract class BuildFileUsageScan : ValueSource<Boolean, BuildFileUsageScan.Params> {

    interface Params : ValueSourceParameters {
        val root: DirectoryProperty
        val depth: Property<Int>
        val patterns: ListProperty<String>
    }

    override fun obtain(): Boolean =
        ProjectDiscovery.buildFilesMention(parameters.root.get().asFile, parameters.depth.get(), parameters.patterns.get())
}

/** The directories (of the given relative ones) that hold JVM source roots: `src/{main,test}/{java,kotlin}`. */
abstract class JvmSourceScan : ValueSource<List<String>, JvmSourceScan.Params> {

    interface Params : ValueSourceParameters {
        val root: DirectoryProperty
        val directories: ListProperty<String>
    }

    override fun obtain(): List<String> = with(parameters) {
        val base = root.get().asFile
        directories.get().filter { directory ->
            ProjectDiscovery.JVM_SOURCE_ROOTS.any { File(File(base, directory), it).isDirectory }
        }.sorted()
    }
}
