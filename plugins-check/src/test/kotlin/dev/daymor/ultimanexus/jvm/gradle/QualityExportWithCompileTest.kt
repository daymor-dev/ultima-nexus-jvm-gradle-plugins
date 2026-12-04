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
 * GradleTestKit tests that the quality export and the compile tasks can share one invocation: `app` depends on
 * `lib`, so the compile classpath of `app` names the class directory that `lib:compileJava` produces. The export
 * has no dependency on compilation (it also runs on sources that do not compile), so the build must treat that
 * path as data, not as a file the task reads; otherwise Gradle's task validation fails with an implicit
 * dependency. Whether the project was compiled is read from the export's own classes directory, which the
 * compile task is ordered before.
 */
class QualityExportWithCompileTest {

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
            .withSubproject("lib", "plugins {\n    `java-library`\n    id(\"$exportPluginId\")\n}")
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
            .withSourceFile("lib/src/main/java/example/Lib.java", "package example;\n\npublic final class Lib {\n}\n")
            .withSourceFile("app/src/main/java/example/App.java", "package example;\n\npublic final class App {\n    Lib lib;\n}\n")
    }

    private val output get() = File(tempDir, "build/quality-tools/tools.json")

    @Suppress("UNCHECKED_CAST")
    private fun parse(file: File): Map<String, Any?> = JsonSlurper().parse(file) as Map<String, Any?>

    @Test
    fun `a project export runs in one invocation with the compile task of the project it depends on`() {
        val result = fixture().build(":lib:compileJava", ":app:exportProjectQualityTools")

        assertThat(result.taskSucceeded(":lib:compileJava")).isTrue()
        assertThat(result.taskSucceeded(":app:exportProjectQualityTools")).isTrue()
    }

    @Test
    fun `the whole export runs in one invocation with the compile tasks`() {
        val result = fixture().build("exportQualityTools", "compileJava")

        assertThat(result.taskSucceeded(":exportQualityTools")).isTrue()
        assertThat(result.taskSucceeded(":lib:compileJava")).isTrue()
        assertThat(result.taskSucceeded(":app:compileJava")).isTrue()
        @Suppress("UNCHECKED_CAST") val projects = parse(output)["projects"] as List<Map<String, Any?>>
        assertThat(projects.map { it["path"] }).containsExactlyInAnyOrder(":lib", ":app")
    }

    @Test
    fun `the export of a project runs after its own compile task when both are requested`() {
        val result = fixture().build(":lib:exportProjectQualityTools", ":lib:compileJava")

        val order = result.tasks.map { it.path }
        assertThat(order.indexOf(":lib:compileJava")).isLessThan(order.indexOf(":lib:exportProjectQualityTools"))
    }

    @Test
    fun `the export alone does not compile`() {
        val result = fixture().build("exportQualityTools")

        assertThat(result.taskSucceeded(":exportQualityTools")).isTrue()
        assertThat(result.tasks.map { it.path }).noneMatch { it.contains("compile") }
    }
}
