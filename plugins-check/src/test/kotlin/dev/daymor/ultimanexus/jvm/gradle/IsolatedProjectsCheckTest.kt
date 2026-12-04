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

import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The root-applied quality plugins run under Isolated Projects: configuring the root project must not reach into
 * the subprojects, and a subproject must not write into the root project's model.
 */
class IsolatedProjectsCheckTest {

    @TempDir
    lateinit var tempDir: File

    private val dependenciesRootPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.dependencies.root"
    private val dependenciesPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.dependencies"
    private val exportPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.quality-export"

    private fun fixture() = GradleProjectFixture(tempDir)

    @Test
    fun `dependencies plugins skip extra source sets without crossing project boundaries`() {
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\")")
            .withBuildScript("plugins { id(\"$dependenciesRootPlugin\") }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("$dependenciesPlugin")
                }
                sourceSets.create("integrationTest")
                """.trimIndent()
            )

        val result = fixture().buildIsolated(":lib:tasks", "--all")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output)
            .contains("computeDominatorTreeCompileMain")
            .doesNotContain("computeDominatorTreeCompileIntegrationTest")
    }

    @Test
    fun `dependencies plugin honours includeSourceSets under isolated projects`() {
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\")")
            .withProperties("dependencyAnalysis.includeSourceSets" to "integrationTest")
            .withBuildScript("plugins { id(\"$dependenciesRootPlugin\") }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("$dependenciesPlugin")
                }
                sourceSets.create("integrationTest")
                """.trimIndent()
            )

        val result = fixture().buildIsolated(":lib:tasks", "--all")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("computeDominatorTreeCompileIntegrationTest")
    }

    @Test
    fun `quality export aggregates the fragments of the Java projects under isolated projects`() {
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\", \"docs\", \"plain\")")
            .withBuildScript("plugins { id(\"$exportPlugin\") }")
            .withSubproject("plain", "plugins { `java-library` }")
            .withSourceFile("plain/src/main/java/example/Plain.java", "package example;\n\npublic final class Plain {\n}\n")
            .withSubproject("lib", "plugins {\n    `java-library`\n    id(\"$exportPlugin\")\n}")
            .withSubproject("docs", "plugins { id(\"$exportPlugin\") }")
            .withSourceFile("lib/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")

        val result = fixture().buildIsolated("exportQualityTools")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.taskSucceeded(":exportQualityTools")).isTrue()
        assertThat(result.taskSucceeded(":lib:exportProjectQualityTools")).isTrue()
        val json = File(tempDir, "build/quality-tools/tools.json").readText()
        assertThat(json).contains("\":lib\"").doesNotContain("\":docs\"").doesNotContain("\":plain\"")
    }

    @Test
    fun `the whole check bundle configures a Java project under isolated projects`() {
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\")")
            .withBuildScript("plugins { id(\"$exportPlugin\") }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("dev.daymor.ultimanexus.jvm.gradle.bundle.check")
                }
                """.trimIndent()
            )
            .withSourceFile("lib/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")

        val result = fixture().buildIsolated(":lib:qualityGate", "--dry-run")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
    }

    @Test
    fun `quality export is reused from the configuration cache under isolated projects`() {
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\")")
            .withBuildScript("plugins { id(\"$exportPlugin\") }")
            .withSubproject("lib", "plugins {\n    `java-library`\n    id(\"$exportPlugin\")\n}")

        fixture().buildIsolated("exportQualityTools")
        val second = fixture().buildIsolated("exportQualityTools")

        assertThat(second.output).contains("Configuration cache entry reused")
    }
}
