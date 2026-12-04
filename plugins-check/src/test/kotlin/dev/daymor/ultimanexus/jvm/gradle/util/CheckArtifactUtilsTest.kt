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

import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.createCheckConfiguration
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.resolveCheckJarOrNull
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ExternalModuleDependencyBundle
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionConstraint
import org.gradle.api.provider.Provider
import org.gradle.plugin.use.PluginDependency
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Optional
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CheckArtifactUtilsTest {

    @TempDir
    lateinit var tempDir: File

    private fun createTestJar(vararg entries: Pair<String, String>): File {
        val jarFile = File(tempDir, "test.jar")
        ZipOutputStream(jarFile.outputStream()).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return jarFile
    }

    private val project: Project by lazy { ProjectBuilder.builder().withProjectDir(tempDir).build() }

    private fun Configuration.coordinates(): List<String> =
        dependencies.filterIsInstance<ExternalModuleDependency>().map { "${it.group}:${it.name}:${it.version}" }

    @Nested
    inner class CreateCheckConfiguration {

        @Test
        fun `creates a resolvable, non-consumable configuration`() {
            val result = project.createCheckConfiguration("testConfig", null)

            assertThat(result.name).isEqualTo("testConfig")
            assertThat(result.isCanBeConsumed).isFalse()
            assertThat(result.isCanBeResolved).isTrue()
        }

        @Test
        fun `adds the catalog entry instead of the fallback when the catalog has one`() {
            val catalogEntry = project.providers.provider<MinimalExternalModuleDependency> {
                throw CatalogEntryRealized()
            }
            val catalog = SingleLibraryCatalog("ultima-nexus-jvm-check", catalogEntry)

            val result = project.createCheckConfiguration("testConfig", catalog)

            assertThatThrownBy { result.dependencies.toList() }.isInstanceOf(CatalogEntryRealized::class.java)
        }

        @Test
        fun `adds the fallback coordinate when version catalog is null`() {
            val result = project.createCheckConfiguration("testConfig", null)

            assertThat(result.coordinates()).containsExactly(DependencyUtils.Fallbacks.ULTIMA_NEXUS_JVM_CHECK)
        }

        @Test
        fun `adds the fallback coordinate when library not in catalog`() {
            val catalog = SingleLibraryCatalog("another-library", project.providers.provider { error("unused") })

            val result = project.createCheckConfiguration("testConfig", catalog)

            assertThat(result.coordinates()).containsExactly(DependencyUtils.Fallbacks.ULTIMA_NEXUS_JVM_CHECK)
        }
    }

    @Nested
    inner class ResolveCheckJarOrNull {

        private fun configurationOf(vararg files: File): Configuration =
            project.configurations.create("checkJar").also { config ->
                project.dependencies.add(config.name, project.files(*files))
            }

        @Test
        fun `returns jar file when found`() {
            val jarFile = File(tempDir, "ultima-nexus-jvm-check-0.9.0.jar").apply { createNewFile() }

            val result = configurationOf(jarFile).resolveCheckJarOrNull()

            assertThat(result).isEqualTo(jarFile)
        }

        @Test
        fun `returns null when jar not found in resolved files`() {
            val otherFile = File(tempDir, "other-artifact-1.0.0.jar").apply { createNewFile() }

            val result = configurationOf(otherFile).resolveCheckJarOrNull()

            assertThat(result).isNull()
        }

        @Test
        fun `returns null when no files resolved`() {
            val result = configurationOf().resolveCheckJarOrNull()

            assertThat(result).isNull()
        }

        @Test
        fun `returns null when resolution fails`() {
            val configuration = project.configurations.create("unresolvable")
            project.dependencies.add(configuration.name, "dev.daymor.missing:missing-artifact:1.0.0")

            val result = configuration.resolveCheckJarOrNull()

            assertThat(result).isNull()
        }
    }

    @Nested
    inner class ReadFromJar {

        @Test
        fun `extracts entry content from jar`() {
            val jarFile = createTestJar("config/checkstyle.xml" to "<config>test</config>")

            val content = CheckArtifactUtils.readFromJar(jarFile, "config/checkstyle.xml")

            assertThat(content).isEqualTo("<config>test</config>")
        }

        @Test
        fun `throws error when entry not found`() {
            val jarFile = createTestJar("other.txt" to "content")

            assertThatThrownBy {
                CheckArtifactUtils.readFromJar(jarFile, "missing.xml")
            }.isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("Entry missing.xml not found")
        }

        @Test
        fun `answers null for a missing entry when reading tolerantly`() {
            val jarFile = createTestJar("other.txt" to "content")

            assertThat(CheckArtifactUtils.readFromJarOrNull(jarFile, "missing.xml")).isNull()
        }

        @Test
        fun `handles nested paths in jar`() {
            val jarFile = createTestJar(
                "deep/nested/path/file.txt" to "nested content"
            )

            val content = CheckArtifactUtils.readFromJar(jarFile, "deep/nested/path/file.txt")

            assertThat(content).isEqualTo("nested content")
        }

        @Test
        fun `reads multiple entries from same jar`() {
            val jarFile = createTestJar(
                "file1.txt" to "content1",
                "file2.txt" to "content2"
            )

            val content1 = CheckArtifactUtils.readFromJar(jarFile, "file1.txt")
            val content2 = CheckArtifactUtils.readFromJar(jarFile, "file2.txt")

            assertThat(content1).isEqualTo("content1")
            assertThat(content2).isEqualTo("content2")
        }

        @Test
        fun `handles empty file content`() {
            val jarFile = createTestJar("empty.txt" to "")

            val content = CheckArtifactUtils.readFromJar(jarFile, "empty.txt")

            assertThat(content).isEmpty()
        }

        @Test
        fun `handles multiline content`() {
            val multilineContent = """
                line1
                line2
                line3
            """.trimIndent()
            val jarFile = createTestJar("multiline.txt" to multilineContent)

            val content = CheckArtifactUtils.readFromJar(jarFile, "multiline.txt")

            assertThat(content).isEqualTo(multilineContent)
        }

        @Test
        fun `handles special characters in content`() {
            val specialContent = "<xml attr=\"value\">content & more</xml>"
            val jarFile = createTestJar("special.xml" to specialContent)

            val content = CheckArtifactUtils.readFromJar(jarFile, "special.xml")

            assertThat(content).isEqualTo(specialContent)
        }
    }

    private class CatalogEntryRealized : RuntimeException()

    private class SingleLibraryCatalog(
        private val alias: String,
        private val library: Provider<MinimalExternalModuleDependency>,
    ) : VersionCatalog {

        override fun getName(): String = "libs"

        override fun findLibrary(alias: String): Optional<Provider<MinimalExternalModuleDependency>> =
            if (alias == this.alias) Optional.of(library) else Optional.empty()

        override fun findBundle(alias: String): Optional<Provider<ExternalModuleDependencyBundle>> = Optional.empty()

        override fun findVersion(alias: String): Optional<VersionConstraint> = Optional.empty()

        override fun findPlugin(alias: String): Optional<Provider<PluginDependency>> = Optional.empty()

        override fun getLibraryAliases(): List<String> = listOf(alias)

        override fun getBundleAliases(): List<String> = emptyList()

        override fun getVersionAliases(): List<String> = emptyList()

        override fun getPluginAliases(): List<String> = emptyList()
    }

    @Nested
    inner class ResolveLicenseHeader {

        @Test
        fun `names the company in the header the artifact ships and leaves the year to Spotless`() {
            val jarFile = createTestJar("apache-license-header.txt" to "/*\n * Copyright (C) \$YEAR \$COMPANY.\n */")

            val header = CheckArtifactUtils.resolveLicenseHeader(jarFile, "daymor")

            assertThat(header).isEqualTo("/*\n * Copyright (C) \$YEAR daymor.\n */")
        }

        @Test
        fun `falls back to a bare copyright line when the artifact is not resolvable`() {
            val header = CheckArtifactUtils.resolveLicenseHeader(null, "daymor")

            assertThat(header).isEqualTo("/*\n * Copyright (C) \$YEAR daymor.\n */")
        }
    }

    @Nested
    inner class SelectLicenseHeader {

        @Test
        fun `prefers the project's own text`() {
            val file = File(tempDir, "header.txt").apply { writeText("/* from file */") }

            val header = CheckArtifactUtils.selectLicenseHeader("/* own */", file) { error("default read") }

            assertThat(header).isEqualTo("/* own */")
        }

        @Test
        fun `reads the project's own file when no text is set`() {
            val file = File(tempDir, "header.txt").apply { writeText("/* from file */") }

            val header = CheckArtifactUtils.selectLicenseHeader(null, file) { error("default read") }

            assertThat(header).isEqualTo("/* from file */")
        }

        @Test
        fun `falls back to the default only when the project sets neither`() {
            val header = CheckArtifactUtils.selectLicenseHeader(null, null) { "/* default */" }

            assertThat(header).isEqualTo("/* default */")
        }
    }
}
