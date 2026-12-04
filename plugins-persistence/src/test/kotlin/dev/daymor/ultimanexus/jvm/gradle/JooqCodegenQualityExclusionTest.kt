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

class JooqCodegenQualityExclusionTest {

    @TempDir
    lateinit var tempDir: File

    private fun excludesOf(task: String): String {
        val result = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"consumer\"")
            .withBuildScript(
                """
                plugins {
                    java
                    pmd
                    checkstyle
                    id("${PluginIds.Feature.JOOQ_CODEGEN}")
                }

                tasks.register("printExcludes") {
                    val pmd = tasks.named<Pmd>("pmdMain")
                    val checkstyle = tasks.named<Checkstyle>("checkstyleMain")
                    doLast {
                        println("PMD_EXCLUDES=" + pmd.get().excludes)
                        println("CHECKSTYLE_EXCLUDES=" + checkstyle.get().excludes)
                    }
                }
                """.trimIndent()
            )
            .build("printExcludes")
        return result.output.lines().first { it.startsWith("$task=") }
    }

    @Test
    fun `generated jooq sources are excluded from PMD`() {
        assertThat(excludesOf("PMD_EXCLUDES")).contains("**/jooq/**")
    }

    @Test
    fun `generated jooq sources are excluded from Checkstyle`() {
        assertThat(excludesOf("CHECKSTYLE_EXCLUDES")).contains("**/jooq/**")
    }
}
