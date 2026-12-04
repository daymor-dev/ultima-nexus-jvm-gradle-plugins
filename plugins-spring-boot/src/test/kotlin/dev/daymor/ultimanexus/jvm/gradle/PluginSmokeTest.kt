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

import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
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
    inner class SpringBootApplicationPlugin {

        @Test
        fun `spring-boot-application plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.SPRING_BOOT_APPLICATION}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootLibraryPlugin {

        @Test
        fun `spring-boot-library plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.SPRING_BOOT_LIBRARY}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootConfigurationProcessorPlugin {

        @Test
        fun `adds the BOM-aligned configuration processor and keeps additional metadata out of the jar`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.SPRING_BOOT_CONFIGURATION_PROCESSOR}")
                    }

                    tasks.register("describe") {
                        val processors = configurations.getByName("annotationProcessor").dependencies
                            .map { it.group + ":" + it.name }
                        val jarExcludes = tasks.named<Jar>("jar").map { it.excludes.toList() }
                        doLast {
                            println("processors=" + processors.sorted().joinToString())
                            println("jarExcludes=" + jarExcludes.get().joinToString())
                        }
                    }
                    """.trimIndent()
                )

            val result = fixture().build("describe")

            assertThat(result.output).contains(
                "processors=org.springframework.boot:spring-boot-configuration-processor, " +
                    "org.springframework.boot:spring-boot-dependencies"
            )
            assertThat(result.output).contains("jarExcludes=META-INF/additional-spring-configuration-metadata.json")
        }
    }

    @Nested
    inner class SpringBootTestPlugin {

        @Test
        fun `spring-boot-test plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        java
                        id("${PluginIds.Dependency.SPRING_BOOT_TEST}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootSimpleApplicationBundle {

        @Test
        fun `spring-boot-simple-application bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_SIMPLE_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootSimpleLibraryBundle {

        @Test
        fun `spring-boot-simple-library bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_SIMPLE_LIBRARY}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootCompleteApplicationBundle {

        @Test
        fun `spring-boot-complete-application bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_COMPLETE_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootCompleteLibraryBundle {

        @Test
        fun `spring-boot-complete-library bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_COMPLETE_LIBRARY}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class GraalvmNativePlugin {

        @Test
        fun `graalvm-native plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.GRAALVM_NATIVE}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootAotPlugin {

        @Test
        fun `spring-boot-aot plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Feature.SPRING_BOOT_AOT}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootNativeApplicationBundle {

        @Test
        fun `spring-boot-native-application bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_NATIVE_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class SpringBootNativeCompleteApplicationBundle {

        @Test
        fun `spring-boot-native-complete-application bundle applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_NATIVE_COMPLETE_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class QualityLifecycleGraph {

        private fun plannedTasks(task: String): List<String> {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withBuildScript(
                    """
                    plugins {
                        id("${PluginIds.Bundle.SPRING_BOOT_COMPLETE_APPLICATION}")
                    }
                    """.trimIndent()
                )
                .withProperties("groupId" to "com.example.test")
            return fixture().build(task, "--dry-run").output.lines()
                .filter { it.startsWith(":") }
                .map { it.substringBefore(' ') }
        }

        @Test
        fun `qualityFast runs formatting check and static style checks but no deep analysis`() {
            val tasks = plannedTasks("qualityFast")

            assertThat(tasks).contains(":spotlessCheck", ":checkstyleMain", ":pmdMain", ":compileJava")
            assertThat(tasks).noneMatch { it.startsWith(":spotbugs") }
            assertThat(tasks).doesNotContain(":detectClasspathCollisions", ":spotlessApply")
            assertThat(tasks).noneMatch { it.contains("projectHealth", ignoreCase = true) }
        }

        @Test
        fun `qualityGate checks formatting without rewriting sources`() {
            val tasks = plannedTasks("qualityGate")

            assertThat(tasks).contains(":spotlessCheck", ":detectClasspathCollisions")
            assertThat(tasks).doesNotContain(":spotlessApply")
        }

        @Test
        fun `qualityFix applies formatting`() {
            val tasks = plannedTasks("qualityFix")

            assertThat(tasks).contains(":spotlessApply").doesNotContain(":spotlessCheck")
        }

        @Test
        fun `no quality lifecycle reaches AOT processing or the SBOM`() {
            listOf("qualityFast", "qualityCheck", "qualityGate", "check").forEach { lifecycle ->
                val tasks = plannedTasks(lifecycle)

                assertThat(tasks).`as`(lifecycle).noneMatch {
                    it.contains("Aot") || it.startsWith(":cyclonedx")
                }
            }
        }
    }
}
