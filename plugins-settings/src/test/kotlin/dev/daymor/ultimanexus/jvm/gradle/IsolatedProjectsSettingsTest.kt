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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The settings plugins run under Isolated Projects. Their per-project callbacks are serialisable
 * `gradle.lifecycle` actions, so a multi-project build configures every project on its own.
 */
class IsolatedProjectsSettingsTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun kindScript(name: String, pluginId: String) =
        "tasks.register(\"kind\") {\n" +
            "    val applied = project.plugins.hasPlugin(\"$pluginId\")\n" +
            "    doLast { println(\"kind-$name=\" + applied) }\n}"

    @Test
    fun `the bundle action applies plugins by id to the root, platform and other projects`() {
        fixture()
            .withSettings(
                """
                import dev.daymor.ultimanexus.jvm.gradle.settings.ProjectLifecycleActions

                plugins {
                    id("${PluginIds.Feature.PROJECT_STRUCTURE}")
                }
                rootProject.name = "iso-bundles"

                gradle.lifecycle.beforeProject(
                    ProjectLifecycleActions.ApplyBundles(
                        rootPlugin = "base",
                        platformPlugin = "java-platform",
                        defaultPlugin = "java-library",
                        platformPaths = setOf(":bom")
                    )
                )
                """.trimIndent()
            )
            .withBuildScript("")
            .withSubproject("bom", kindScript("bom", "java-platform"))
            .withSubproject("app", kindScript("app", "java-library"))
        File(tempDir, ".git/hooks").mkdirs()

        val result = fixture().buildIsolated(":bom:kind", ":app:kind")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("kind-bom=true").contains("kind-app=true")
    }

    @Test
    fun `the project-structure plugin publishes the exact project layout to every project`() {
        fixture()
            .withSettings(
                """
                plugins {
                    id("${PluginIds.Feature.PROJECT_STRUCTURE}")
                }
                rootProject.name = "iso-layout"
                """.trimIndent()
            )
            .withProperties("projectStructureDepth" to "2")
            .withBuildScript("")
            .withSubproject("lib", layoutScript())
            .withSourceFile("elsewhere/manual/build.gradle.kts", layoutScript())
        File(tempDir, ".git/hooks").mkdirs()

        val result = fixture().buildIsolated(":lib:layout")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains(":lib|lib").contains(":manual|elsewhere/manual")
    }

    private fun layoutScript() =
        "tasks.register(\"layout\") {\n" +
            "    val layoutValue = project.findProperty(\"ultimaNexus.projectLayout\").toString()\n" +
            "    doLast { println(\"layout=\" + layoutValue) }\n}"

    @Test
    fun `maven central publishing groups the publish tasks of every project`() {
        fixture()
            .withSettings(
                """
                plugins {
                    id("${PluginIds.Feature.PROJECT_STRUCTURE}")
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-maven-central")
                }
                rootProject.name = "iso-publish"
                """.trimIndent()
            )
            .withBuildScript("")
            .withSubproject("lib", "plugins { `java-library`; `maven-publish` }")
        File(tempDir, ".git/hooks").mkdirs()

        val result = fixture().buildIsolated(":lib:tasks", "--all")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }

    @Test
    fun `maven central publishing registers the split bundle task on the root project`() {
        fixture()
            .withSettings(
                """
                plugins {
                    id("${PluginIds.Feature.PROJECT_STRUCTURE}")
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-maven-central")
                }
                rootProject.name = "iso-bundles"
                """.trimIndent()
            )
            .withBuildScript("")
            .withSubproject("lib", "plugins { `java-library`; `maven-publish` }")
        File(tempDir, ".git/hooks").mkdirs()

        val result = fixture().buildIsolated(":tasks", "--all")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("centralBundles")
    }
}
