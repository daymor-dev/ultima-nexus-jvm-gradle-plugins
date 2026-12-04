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

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.UnexpectedBuildSuccess
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

/**
 * Guard for an upstream defect, not a test of our plugins: since Kotlin Gradle plugin 2.4.20 the Kotlin/Wasm npm
 * resolver (`WasmNpmResolverPlugin`) reads the root project's `plugins` (2.5.0-Beta2: `extensions`) from every
 * multiplatform module, which Isolated Projects rejects, so a module with a `wasmJs` target cannot be configured
 * under the flag in a multi-project build. Upstream: KT-80311, KT-89478, KT-89517 and
 * JetBrains/kotlin#9171 (read 2026-10-23); 2.4.21 and 2.5.0-Beta2 are still affected.
 *
 * The build resolves the newest Kotlin Gradle plugin of the 2.4 line and the newest release of any line from the
 * plugin repositories (dynamic versions), so the guard fails the day a Kotlin release fixes the defect. It needs
 * the plugin portal or Maven Central, like the other tests that resolve third-party plugins. The Kotlin plugin
 * 2.4.20 that our own plugins compile against is not affected (`IsolatedProjectsMultiplatformTest`).
 */
class IsolatedProjectsKotlinWasmTest {

    @TempDir
    lateinit var tempDir: File

    @ParameterizedTest
    @ValueSource(strings = ["2.4.+", "latest.release"])
    fun `the kotlin wasm target still violates isolated projects upstream`(kotlinVersion: String) {
        File(tempDir, "settings.gradle.kts").writeText(
            """
            pluginManagement {
                resolutionStrategy {
                    eachPlugin {
                        if (requested.id.id == "org.jetbrains.kotlin.multiplatform") {
                            useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlinVersion")
                        }
                    }
                }
            }
            rootProject.name = "iso-kotlin-wasm"
            include("kmp")
            """.trimIndent()
        )
        File(tempDir, "build.gradle.kts").writeText("")
        File(tempDir, "kmp").mkdirs()
        File(tempDir, "kmp/build.gradle.kts").writeText(
            """
            import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

            plugins { kotlin("multiplatform") }

            repositories { mavenCentral() }

            kotlin {
                @OptIn(ExperimentalWasmDsl::class)
                wasmJs { browser() }
            }
            """.trimIndent()
        )

        val runner = GradleRunner.create()
            .withProjectDir(tempDir)
            .withArguments(":kmp:help", "-Dorg.gradle.unsafe.isolated-projects=true", "--configuration-cache")
            .forwardOutput()

        val result = try {
            runner.buildAndFail()
        } catch (fixed: UnexpectedBuildSuccess) {
            throw AssertionError(
                "Kotlin Gradle plugin $kotlinVersion configures a wasmJs target under Isolated Projects: upstream fixed " +
                    "KT-80311. Delete this guard, drop the Kotlin row of 'Limits that come from other plugins' in " +
                    "isolated-projects.adoc and declare compatibility.",
                fixed
            )
        }

        assertThat(result.output).contains("WasmNpmResolverPlugin").contains("cannot access")
    }
}
