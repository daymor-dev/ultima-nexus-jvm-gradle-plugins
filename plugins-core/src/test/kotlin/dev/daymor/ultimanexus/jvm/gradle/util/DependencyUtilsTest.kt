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

import dev.daymor.ultimanexus.jvm.gradle.config.Messages
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ExternalModuleDependencyBundle
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.artifacts.VersionConstraint
import org.gradle.api.provider.Provider
import org.gradle.plugin.use.PluginDependency
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Optional

class DependencyUtilsTest {

    @TempDir
    lateinit var tempDir: File

    private val project: Project by lazy { ProjectBuilder.builder().withProjectDir(tempDir).build() }

    private fun library(): Provider<MinimalExternalModuleDependency> =
        project.providers.provider<MinimalExternalModuleDependency> { error("Never resolved by these tests") }

    private fun version(notation: String): VersionConstraint =
        (project.dependencies.create(notation) as ExternalModuleDependency).versionConstraint

    private fun registerCatalogs(catalogs: VersionCatalogsExtension) {
        project.extensions.add(VersionCatalogsExtension::class.java, "versionCatalogs", catalogs)
    }

    @Nested
    inner class GetLibsCatalogOrNull {

        @Test
        fun `returns catalog when present`() {
            val catalog = InMemoryVersionCatalog()
            registerCatalogs(InMemoryCatalogs(mapOf("libs" to catalog)))

            val result = DependencyUtils.getLibsCatalogOrNull(project)

            assertThat(result).isSameAs(catalog)
        }

        @Test
        fun `returns null when catalogs extension not found`() {
            val result = DependencyUtils.getLibsCatalogOrNull(project)

            assertThat(result).isNull()
        }

        @Test
        fun `returns null when libs catalog not found`() {
            registerCatalogs(InMemoryCatalogs(mapOf("other" to InMemoryVersionCatalog())))

            val result = DependencyUtils.getLibsCatalogOrNull(project)

            assertThat(result).isNull()
        }

        @Test
        fun `returns null when the catalog lookup fails`() {
            registerCatalogs(FailingCatalogs())

            val result = DependencyUtils.getLibsCatalogOrNull(project)

            assertThat(result).isNull()
        }
    }

    @Nested
    inner class GetLibsCatalog {

        @Test
        fun `returns catalog when present`() {
            val catalog = InMemoryVersionCatalog()
            registerCatalogs(InMemoryCatalogs(mapOf("libs" to catalog)))

            val result = DependencyUtils.getLibsCatalog(project)

            assertThat(result).isSameAs(catalog)
        }

        @Test
        fun `throws when catalog not found`() {
            assertThatThrownBy {
                DependencyUtils.getLibsCatalog(project)
            }.isInstanceOf(GradleException::class.java)
                .hasMessage(Messages.VERSION_CATALOG_NOT_FOUND)
        }
    }

    @Nested
    inner class GetLibrary {

        @Test
        fun `returns library provider when found`() {
            val libraryProvider = library()
            val catalog = InMemoryVersionCatalog(libraries = mapOf("assertj-core" to libraryProvider))

            val result = DependencyUtils.getLibrary(catalog, "assertj-core")

            assertThat(result).isSameAs(libraryProvider)
        }

        @Test
        fun `throws when library not found`() {
            assertThatThrownBy {
                DependencyUtils.getLibrary(InMemoryVersionCatalog(), "missing-lib")
            }.isInstanceOf(GradleException::class.java)
                .hasMessage(Messages.libraryNotFound("missing-lib"))
        }
    }

    @Nested
    inner class GetLibraryOrNull {

        @Test
        fun `returns library provider when found`() {
            val libraryProvider = library()
            val catalog = InMemoryVersionCatalog(libraries = mapOf("assertj-core" to libraryProvider))

            val result = DependencyUtils.getLibraryOrNull(catalog, "assertj-core")

            assertThat(result).isSameAs(libraryProvider)
        }

        @Test
        fun `returns null when library not found`() {
            val result = DependencyUtils.getLibraryOrNull(InMemoryVersionCatalog(), "missing-lib")

            assertThat(result).isNull()
        }
    }

    @Nested
    inner class GetVersion {

        @Test
        fun `returns version string when found`() {
            val catalog = InMemoryVersionCatalog(versions = mapOf("jspecify" to version("org.jspecify:jspecify:1.0.0")))

            val result = DependencyUtils.getVersion(catalog, "jspecify")

            assertThat(result).isEqualTo("1.0.0")
        }

        @Test
        fun `throws when version not found`() {
            assertThatThrownBy {
                DependencyUtils.getVersion(InMemoryVersionCatalog(), "missing-version")
            }.isInstanceOf(GradleException::class.java)
                .hasMessage(Messages.versionNotFound("missing-version"))
        }
    }

    @Nested
    inner class GetVersionOrNull {

        @Test
        fun `returns version string when found`() {
            val catalog = InMemoryVersionCatalog(versions = mapOf("jspecify" to version("org.jspecify:jspecify:1.0.0")))

            val result = DependencyUtils.getVersionOrNull(catalog, "jspecify")

            assertThat(result).isEqualTo("1.0.0")
        }

        @Test
        fun `returns null when version not found`() {
            val result = DependencyUtils.getVersionOrNull(InMemoryVersionCatalog(), "missing-version")

            assertThat(result).isNull()
        }
    }

    private class InMemoryVersionCatalog(
        private val libraries: Map<String, Provider<MinimalExternalModuleDependency>> = emptyMap(),
        private val versions: Map<String, VersionConstraint> = emptyMap(),
    ) : VersionCatalog {

        override fun getName(): String = "libs"

        override fun findLibrary(alias: String): Optional<Provider<MinimalExternalModuleDependency>> =
            Optional.ofNullable(libraries[alias])

        override fun findBundle(alias: String): Optional<Provider<ExternalModuleDependencyBundle>> = Optional.empty()

        override fun findVersion(alias: String): Optional<VersionConstraint> = Optional.ofNullable(versions[alias])

        override fun findPlugin(alias: String): Optional<Provider<PluginDependency>> = Optional.empty()

        override fun getLibraryAliases(): List<String> = libraries.keys.toList()

        override fun getBundleAliases(): List<String> = emptyList()

        override fun getVersionAliases(): List<String> = versions.keys.toList()

        override fun getPluginAliases(): List<String> = emptyList()
    }

    private class InMemoryCatalogs(private val catalogs: Map<String, VersionCatalog>) : VersionCatalogsExtension {

        override fun find(name: String): Optional<VersionCatalog> = Optional.ofNullable(catalogs[name])

        override fun getCatalogNames(): Set<String> = catalogs.keys

        override fun iterator(): MutableIterator<VersionCatalog> = catalogs.values.toMutableList().iterator()
    }

    private class FailingCatalogs : VersionCatalogsExtension {

        override fun find(name: String): Optional<VersionCatalog> = error("Catalog lookup failed")

        override fun getCatalogNames(): Set<String> = emptySet()

        override fun iterator(): MutableIterator<VersionCatalog> = mutableListOf<VersionCatalog>().iterator()
    }
}
