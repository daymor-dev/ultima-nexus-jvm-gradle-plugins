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
import dev.daymor.ultimanexus.jvm.gradle.util.RemotePublishSigning
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Signing is mandatory only for an upload to a remote repository. The decision is taken without reading the task
 * graph, so the plugin also runs with the configuration cache and Isolated Projects.
 */
class PublishSigningTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun project() {
        fixture()
            .withSettings("rootProject.name = \"signing-fixture\"\ninclude(\"lib\")")
            .withProperties("groupId" to "com.example.test")
            .withBuildScript("")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("${PluginIds.Feature.PUBLISH}")
                }
                publishing.repositories.maven {
                    name = "local"
                    url = uri(layout.buildDirectory.dir("repo"))
                }
                """.trimIndent()
            )
    }

    @Test
    fun `an upload to a remote repository without a signing key fails before it uploads`() {
        project()

        val result = fixture().runner(":lib:publishAllPublicationsToLocalRepository").buildAndFail()

        assertThat(result.output).contains(RemotePublishSigning.MESSAGE)
        assertThat(File(tempDir, "lib/build/repo")).doesNotExist()
    }

    @Test
    fun `the publish plugin configures under isolated projects without reading the task graph`() {
        project()

        val result = fixture().buildIsolated(":lib:tasks", "--all")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("publishAllPublicationsToLocalRepository")
    }
}
