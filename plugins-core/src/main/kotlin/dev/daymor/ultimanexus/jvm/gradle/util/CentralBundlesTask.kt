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

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.gradle.api.Action
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileVisitDetails
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Zips signed Maven publications (Maven repository layout) into one or more Maven Central Portal bundles, each at
 * most [maxMegabytes] large and in dependency order (see [CentralBundlePlanner]).
 *
 * Writes `central-bundle-<i>-of-<n>.zip` for every bundle, a manifest `central-bundles.txt` (bundle file, number of
 * components, size in bytes, SHA-256) and the upload helper `upload-central-bundles.sh`, which uploads the bundles
 * in manifest order and waits for each to be VALIDATED. Refuses unsigned files and `-SNAPSHOT` versions.
 */
@DisableCachingByDefault(because = "Writes zips, a manifest and an upload script: a cache entry cannot restore them with the same checksums")
abstract class CentralBundlesTask : DefaultTask() {

    /** The published files: directories or trees in Maven repository layout, one or many components. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val publications: ConfigurableFileCollection

    /** Only the components of this version are bundled (older versions left in a staging directory are ignored). */
    @get:Input
    @get:Optional
    abstract val version: Property<String>

    /** The size limit of one bundle in megabytes (1 MB = 1,000,000 bytes), default 900, at most 1000 (Central's 1 GB). */
    @get:Input
    abstract val maxMegabytes: Property<Int>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun bundle() {
        val files = collect()
        if (files.isEmpty()) {
            throw GradleException("Nothing was staged: run with the signing key configured.")
        }
        verify(files)
        val units = unitsOf(files)
        val bundles = try {
            CentralBundlePlanner.plan(units.map { it.unit }, maxMegabytes.getOrElse(CentralBundlePlanner.DEFAULT_MAX_MEGABYTES) * CentralBundlePlanner.BYTES_PER_MEGABYTE)
        } catch (e: BundlePlanException) {
            throw GradleException(e.message ?: "The bundles cannot be planned.", e)
        }
        val byKey = units.associateBy { it.unit.key }
        val out = outputDirectory.get().asFile
        clean(out)
        val rows = bundles.mapIndexed { index, members ->
            val name = bundleName(index + 1, bundles.size)
            val zip = File(out, name)
            writeZip(zip, members.flatMap { byKey.getValue(it.key).files })
            if (zip.length() > CentralBundlePlanner.CENTRAL_LIMIT_BYTES) {
                throw GradleException("$name is ${zip.length()} bytes, above the 1 GB Maven Central limit.")
            }
            ManifestRow(name, members.size, zip.length(), sha256(zip))
        }
        File(out, MANIFEST).writeText(manifest(rows))
        writeUploadScript(File(out, UPLOAD_SCRIPT))
        rows.forEach {
            logger.lifecycle("{}: {} components, {} bytes, sha256 {}", it.name, it.components, it.bytes, it.sha256)
        }
        logger.lifecycle("Upload in this order with {}/{} (see the publishing guide).", out, UPLOAD_SCRIPT)
    }

    private class Published(val path: String, val file: File)

    private class UnitFiles(val unit: BundleUnit, val files: List<Published>)

    private fun collect(): List<Published> {
        val found = sortedMapOf<String, File>()
        publications.asFileTree.visit(object : Action<FileVisitDetails> {
            override fun execute(details: FileVisitDetails) {
                if (!details.isDirectory && !details.name.startsWith("maven-metadata")) {
                    found[details.relativePath.pathString] = details.file
                }
            }
        })
        val wanted = version.orNull
        return found.map { Published(it.key, it.value) }.filter {
            wanted == null || CentralBundleMetadata.coordinates(it.path)?.version == wanted
        }
    }

    private fun verify(files: List<Published>) {
        val paths = files.map { it.path }.toSet()
        val unsigned = files.filter { published ->
            CHECKSUM_SUFFIXES.none { published.path.endsWith(it) } && "${published.path}.asc" !in paths
        }
        if (unsigned.isNotEmpty()) {
            throw GradleException("Refusing to bundle unsigned files: " + unsigned.joinToString { it.file.name })
        }
        val snapshots = files.mapNotNull { CentralBundleMetadata.coordinates(it.path) }
            .filter { it.version.endsWith("-SNAPSHOT") }.map { it.key }.distinct()
        if (snapshots.isNotEmpty()) {
            throw GradleException("Maven Central does not accept SNAPSHOT versions: " + snapshots.joinToString())
        }
    }

    private fun unitsOf(files: List<Published>): List<UnitFiles> {
        val grouped = files.groupBy {
            CentralBundleMetadata.coordinates(it.path)
                ?: throw GradleException("Not a Maven repository layout path: ${it.path}")
        }
        val byGroupArtifact = grouped.keys.groupBy { it.group to it.artifact }
        return grouped.map { (coordinates, members) ->
            val dependencies = LinkedHashSet<String>()
            for (member in members.filter { it.path.endsWith(".pom") || it.path.endsWith(".module") }) {
                val refs = member.file.inputStream().use { stream -> dependenciesOf(member.path, stream) }
                for (ref in refs) {
                    byGroupArtifact[ref.group to ref.artifact].orEmpty()
                        .filter { ref.version == null || ref.version == it.version }
                        .forEach { dependencies.add(it.key) }
                }
            }
            UnitFiles(
                BundleUnit(coordinates.key, dependencies, members.sumOf { it.file.length() }),
                members
            )
        }
    }

    private fun dependenciesOf(path: String, stream: InputStream): Set<DependencyRef> =
        if (path.endsWith(".pom")) {
            CentralBundleMetadata.pomDependencies(stream)
        } else {
            CentralBundleMetadata.moduleDependencies(stream)
        }

    private fun clean(out: File) {
        out.mkdirs()
        out.listFiles { f -> f.isFile && (f.name.startsWith(BUNDLE_PREFIX) || f.name == MANIFEST || f.name == UPLOAD_SCRIPT) }
            ?.forEach { it.delete() }
    }

    private fun writeZip(target: File, members: List<Published>) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            for (member in members.sortedBy { it.path }) {
                val entry = ZipEntry(member.path)
                entry.timeLocal = FIXED_TIME
                zip.putNextEntry(entry)
                member.file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private class ManifestRow(val name: String, val components: Int, val bytes: Long, val sha256: String)

    private fun manifest(rows: List<ManifestRow>): String =
        buildString {
            append("# bundle<TAB>components<TAB>bytes<TAB>sha256, in upload order\n")
            rows.forEach { append("${it.name}\t${it.components}\t${it.bytes}\t${it.sha256}\n") }
        }

    private fun writeUploadScript(target: File) {
        val script = CentralBundlesTask::class.java.getResourceAsStream("/$UPLOAD_SCRIPT_RESOURCE")
            ?: throw GradleException("The upload helper is missing from the plugin jar.")
        script.use { input -> target.outputStream().use { copy(input, it) } }
        target.setExecutable(true)
    }

    private fun copy(input: InputStream, output: OutputStream) {
        input.copyTo(output)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MANIFEST = "central-bundles.txt"
        const val UPLOAD_SCRIPT = "upload-central-bundles.sh"
        const val BUNDLE_PREFIX = "central-bundle-"
        private const val UPLOAD_SCRIPT_RESOURCE = "dev/daymor/ultimanexus/jvm/gradle/upload-central-bundles.sh"
        private const val BUFFER = 64 * 1024
        private val FIXED_TIME: LocalDateTime = LocalDateTime.of(1980, 1, 1, 0, 0)
        private val CHECKSUM_SUFFIXES = listOf(".asc", ".md5", ".sha1", ".sha256", ".sha512")

        fun bundleName(index: Int, count: Int): String = "${BUNDLE_PREFIX}$index-of-$count.zip"
    }
}
