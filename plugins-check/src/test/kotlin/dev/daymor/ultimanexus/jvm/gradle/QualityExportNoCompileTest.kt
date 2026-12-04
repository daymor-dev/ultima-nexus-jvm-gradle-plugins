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
import groovy.json.JsonSlurper
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * GradleTestKit tests that the quality export compiles nothing: `lib` applies the PMD convention plugin (so
 * `mergePmdFilter` is in the build), `app` depends on `lib`, and the Java source of `lib` does not compile.
 * Resolving the tool classpaths needs Maven Central or a warm Gradle cache.
 */
class QualityExportNoCompileTest {

    @TempDir
    lateinit var tempDir: File

    private val exportPluginId = "dev.daymor.ultimanexus.jvm.gradle.check.quality-export"

    private fun fixture() = GradleProjectFixture(tempDir)

    @BeforeEach
    fun createProject() {
        fixture()
            .withSettings(
                """
                rootProject.name = "fixture"
                include("lib", "app")
                """.trimIndent()
            )
            .withBuildScript("plugins { id(\"$exportPluginId\") }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("dev.daymor.ultimanexus.jvm.gradle.check.pmd")
                    id("$exportPluginId")
                }

                repositories {
                    mavenCentral()
                }

                pmdConfig {
                    ruleSetFile = "config/pmd/ruleset.xml"
                }
                """.trimIndent()
            )
            .withSubproject(
                "app",
                """
                plugins {
                    `java-library`
                    id("$exportPluginId")
                }

                dependencies {
                    implementation(project(":lib"))
                }
                """.trimIndent()
            )
            .withSourceFile("lib/src/main/java/example/Broken.java", "package example;\n\npublic final class Broken { this does not compile }\n")
            .withSourceFile("app/src/main/java/example/App.java", "package example;\n\npublic final class App {\n}\n")
            .withSourceFile(
                "config/pmd/ruleset.xml",
                """
                <?xml version="1.0"?>
                <ruleset name="fixture" xmlns="http://pmd.sourceforge.net/ruleset/2.0.0">
                  <description>Fixture ruleset</description>
                  <rule ref="category/java/bestpractices.xml/UnusedPrivateField"/>
                </ruleset>
                """.trimIndent()
            )
    }

    private val output get() = File(tempDir, "build/quality-tools/tools.json")

    @Suppress("UNCHECKED_CAST")
    private fun parse(file: File): Map<String, Any?> = JsonSlurper().parse(file) as Map<String, Any?>

    @Test
    fun `the dry run plans no compile task`() {
        val result = fixture().build("exportQualityTools", "--dry-run")

        assertThat(result.output).contains(":exportQualityTools", ":lib:mergePmdFilter")
        assertThat(result.output).doesNotContain("compileJava", "compileKotlin", "compileTestJava", ":jar", ":classes")
    }

    @Test
    fun `exports a project whose source does not compile`() {
        val result = fixture().build("exportQualityTools")

        assertThat(result.taskSucceeded(":exportQualityTools")).isTrue()
        assertThat(result.tasks.map { it.path }).noneMatch { it.contains("compile") }
        @Suppress("UNCHECKED_CAST") val projects = parse(output)["projects"] as List<Map<String, Any?>>
        assertThat(projects.map { it["path"] }).containsExactlyInAnyOrder(":lib", ":app")
        @Suppress("UNCHECKED_CAST") val pmd = (projects.first { it["path"] == ":lib" }["tools"] as Map<String, Map<String, Any?>>).getValue("pmd")
        assertThat(pmd["notes"].toString()).contains("has not been compiled")
    }

    @Test
    fun `the project filter limits the export and writes the fragment`() {
        val result = fixture().build("exportQualityTools", "-PqualityExport.projects=:app")

        assertThat(result.taskSucceeded(":app:exportProjectQualityTools")).isTrue()
        assertThat(result.tasks.map { it.path }).doesNotContain(":lib:exportProjectQualityTools")
        @Suppress("UNCHECKED_CAST") val projects = parse(output)["projects"] as List<Map<String, Any?>>
        assertThat(projects.map { it["path"] }).containsExactly(":app")
        assertThat(File(tempDir, "app/build/quality-tools/project.json")).exists()
    }
}
