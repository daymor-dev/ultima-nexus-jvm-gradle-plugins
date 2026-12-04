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
import java.util.zip.ZipFile

class PluginSmokeTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    @Nested
    inner class PublishPlugin {

        @Test
        fun `publish plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withProperties("groupId" to "com.example.test")
                .withBuildScript(
                    """
                    plugins {
                        `java-library`
                        id("${PluginIds.Feature.PUBLISH}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }

        @Test
        fun `publish plugin registers publishing tasks`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withProperties("groupId" to "com.example.test")
                .withBuildScript(
                    """
                    plugins {
                        `java-library`
                        id("${PluginIds.Feature.PUBLISH}")
                    }
                    """.trimIndent()
                )

            val result = fixture().tasks()

            assertThat(result.output).contains("publish")
        }
    }

    @Nested
    inner class PublishJavaPlugin {

        @Test
        fun `publish-java plugin applies successfully`() {
            fixture()
                .withSettings("rootProject.name = \"test-project\"")
                .withProperties("groupId" to "com.example.test")
                .withBuildScript(
                    """
                    plugins {
                        `java-library`
                        id("${PluginIds.Feature.PUBLISH_JAVA}")
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }

    @Nested
    inner class PublishJavaJars {

        private fun project(vararg sources: Pair<String, String>) {
            val fixture = fixture()
                .withSettings("rootProject.name = \"jars\"")
                .withProperties("groupId" to "com.example.test")
                .withBuildScript(
                    """
                    plugins {
                        `java-library`
                        id("${PluginIds.Feature.PUBLISH_JAVA}")
                    }
                    """.trimIndent()
                )
            sources.forEach { (path, content) -> fixture.withSourceFile(path, content) }
        }

        private fun entries(classifier: String): Set<String> {
            val jar = File(tempDir, "build/libs").listFiles { f -> f.name.endsWith("-$classifier.jar") }!!.single()
            return ZipFile(jar).use { zip -> zip.entries().asSequence().map { it.name }.toSet() }
        }

        @Test
        fun `a module without sources gets a placeholder in the sources and javadoc jars`() {
            project()

            val result = fixture().build("sourcesJar", "javadocJar")

            assertThat(result.taskSucceeded(":javadocJar")).isTrue()
            assertThat(entries("javadoc")).contains("README.txt")
            assertThat(entries("sources")).contains("README.txt")
        }

        @Test
        fun `a module whose only source is a package-info gets the javadoc placeholder`() {
            project("src/main/java/example/package-info.java" to "/** Documents the package. */\npackage example;\n")

            val result = fixture().build("sourcesJar", "javadocJar")

            assertThat(result.taskSucceeded(":javadocJar")).isTrue()
            assertThat(result.task(":javadoc")?.outcome?.name).isEqualTo("SKIPPED")
            assertThat(entries("javadoc")).contains("README.txt")
            assertThat(entries("sources")).contains("example/package-info.java")
        }

        @Test
        fun `a module with sources runs javadoc and has no placeholder`() {
            project(
                "src/main/java/example/Greeter.java" to
                    "package example;\n/** Greets. */\npublic class Greeter {\n/** Says hello. */\npublic String hello() { return \"hi\"; }\n}\n"
            )

            val result = fixture().build("sourcesJar", "javadocJar")

            assertThat(result.taskSucceeded(":javadoc")).isTrue()
            assertThat(entries("javadoc")).contains("index.html").doesNotContain("README.txt")
            assertThat(entries("sources")).contains("example/Greeter.java").doesNotContain("README.txt")
        }

        @Test
        fun `a javadoc error stays an error`() {
            project(
                "src/main/java/example/Broken.java" to
                    "package example;\n/** See {@link Missing}. */\npublic class Broken {}\n"
            )

            val result = fixture().buildAndFail("javadocJar")

            assertThat(result.output).contains("javadoc")
        }
    }

    @Nested
    inner class PublishMavenCentralAggregationPlugin {

        @Test
        fun `publish-maven-central-aggregation plugin applies successfully`() {
            fixture()
                .withSettings(
                    """
                    rootProject.name = "test-project"
                    include(":dummy")
                    """.trimIndent()
                )
                .withSubproject(
                    "dummy",
                    """
                    plugins {
                        `java-library`
                    }
                    """.trimIndent()
                )
                .withBuildScript(
                    """
                    plugins {
                        `java-library`
                        id("${PluginIds.Feature.PUBLISH_MAVEN_CENTRAL_AGGREGATION}")
                    }

                    dependencies {
                        nmcpAggregation(project(":dummy"))
                    }
                    """.trimIndent()
                )

            val result = fixture().help()

            assertThat(result.taskSucceeded(":help")).isTrue()
        }
    }
}
