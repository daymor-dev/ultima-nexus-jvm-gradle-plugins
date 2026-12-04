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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The composite-build settings plugin runs under Isolated Projects: its per-project callback must not capture
 * build-scoped state through the legacy `gradle.beforeProject` hook.
 */
class IsolatedProjectsSettingsTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    @Test
    fun `composite-build shares properties with every project under isolated projects`() {
        fixture()
            .withSettings(
                """
                plugins {
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.composite-build")
                }
                include("lib")
                """.trimIndent()
            )
            .withProperties("rootProjectName" to "iso-fixture")
            .withVersionCatalog("[versions]\nsample = \"1.0\"\n")
            .withSourceFile("gradle/shared.properties", "sharedGreeting=hello\n")
            .withBuildScript("")
            .withSubproject(
                "lib",
                """
                tasks.register("showShared") {
                    val greeting = providers.provider { project.findProperty("sharedGreeting") }
                    doLast { println("shared=" + greeting.orNull) }
                }
                """.trimIndent()
            )

        val first = fixture().buildIsolated(":lib:showShared")

        assertThat(fixture().isolatedProjectsViolations(first.output)).isEmpty()
        assertThat(first.output).contains("shared=hello")
        assertThat(first.output).contains("Configuration cache entry stored")

        val second = fixture().buildIsolated(":lib:showShared")

        assertThat(second.output).contains("Configuration cache entry reused")
    }
}
