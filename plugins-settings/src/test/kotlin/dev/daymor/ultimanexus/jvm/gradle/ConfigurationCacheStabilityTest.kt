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
 * Directory discovery in settings must be a declared configuration-cache input: a repeated invocation reuses
 * the entry, and only a change of the project structure discards it.
 */
class ConfigurationCacheStabilityTest {

    @TempDir
    lateinit var tempDir: File

    private fun project(): GradleProjectFixture {
        File(tempDir, ".git/hooks").mkdirs()
        return GradleProjectFixture(tempDir)
            .withSettings(
                """
                plugins {
                    id("${PluginIds.Feature.PROJECT_STRUCTURE}")
                }
                rootProject.name = "consumer"
                """.trimIndent()
            )
            .withSubproject("core", "")
    }

    private fun run(fixture: GradleProjectFixture): String =
        fixture.runner("projects", "--configuration-cache").build().output

    @Test
    fun `second invocation reuses the configuration cache entry`() {
        val fixture = project()

        val first = run(fixture)
        val second = run(fixture)

        assertThat(first).contains("Configuration cache entry stored")
        assertThat(second).contains("Configuration cache entry reused")
        assertThat(second).doesNotContain("Configuration cache entry stored")
    }

    @Test
    fun `adding a project directory invalidates the entry`() {
        val fixture = project()
        run(fixture)

        fixture.withSubproject("api", "")
        val output = run(fixture)

        assertThat(output).doesNotContain("Configuration cache entry reused")
        assertThat(output).contains("Configuration cache entry stored")
        assertThat(output).contains(":api")
    }

    @Test
    fun `a directory without a build file does not invalidate the entry`() {
        val fixture = project()
        run(fixture)

        File(tempDir, "notes").mkdirs()
        val output = run(fixture)

        assertThat(output).contains("Configuration cache entry reused")
    }
}
