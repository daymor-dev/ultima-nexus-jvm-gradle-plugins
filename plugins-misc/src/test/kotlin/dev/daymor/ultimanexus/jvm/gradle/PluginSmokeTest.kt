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

package dev.daymor.ultimanexus.jvm.gradle

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class PluginSmokeTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    @Nested
    inner class AggregationPlugin {

        @Test
        fun `aggregation plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.AGGREGATION}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class VersionPlatformPlugin {

        @Test
        fun `version-platform plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.VERSION_PLATFORM}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class UseAllCatalogVersionsPlugin {

        @Test
        fun `use-all-catalog-versions plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        `java-platform`
                        id("${PluginIds.Feature.USE_ALL_CATALOG_VERSIONS}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class UltimaNexusApplicationBundle {

        @Test
        fun `ultima-nexus-jvm-application bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.ULTIMA_NEXUS_JVM_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }

        @Test
        fun `exposes the generated multiplatform client as a variant when a client module is named`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"\ninclude(\"client\")")
                .withSubproject("client", "")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.ULTIMA_NEXUS_JVM_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties(
                    "groupId" to "com.example.test",
                    PropertyKeys.Multiplatform.CLIENT_PROJECT to ":client",
                )

            val result = fixture().build("outgoingVariants", "--variant", Defaults.UltimaNexusJvm.KMP_SOURCES_ELEMENTS)

            assertThat(result.output)
                .contains(Defaults.UltimaNexusJvm.KMP_SOURCES_USAGE)
                .contains(Defaults.UltimaNexusJvm.KMP_GENERATED_SOURCES_PATH)
        }
    }

    @Nested
    inner class UltimaNexusLibraryBundle {

        @Test
        fun `ultima-nexus-jvm-library bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.ULTIMA_NEXUS_JVM_LIBRARY}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class GradleProjectRootBundle {

        @Test
        fun `gradle-project-root bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.GRADLE_PROJECT_ROOT}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }
}
