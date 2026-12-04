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
 * The multiplatform settings plugin applies, and the modules of a build that names the Kotlin plugin WITHOUT a
 * version resolve one shared copy of its classes. TestKit already injects the plugin classpath into one scope, so
 * this test cannot reproduce the original clash: [MultiplatformConsumerProofTest] does that against the published
 * artefact. What it can prove is the contract the plugin adds, which is that the ids resolve version-less in every
 * module and that the Android plugin sees the activation framework.
 */
class MultiplatformClasspathPluginTest {

    @TempDir
    lateinit var tempDir: File

    private companion object {

        const val PLUGIN_ID = "dev.daymor.ultimanexus.jvm.gradle.feature.multiplatform-classpath"

        /** Prints the identity of the classloader that holds the Kotlin Multiplatform DSL, once per project. */
        val PROBE = """
            println(
                "kgp-loader[" + project.path + "]=" +
                    System.identityHashCode(org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension::class.java.classLoader)
            )
            val activation = runCatching {
                Class.forName(
                    "javax.activation.DataSource",
                    false,
                    com.android.build.api.dsl.ApplicationExtension::class.java.classLoader,
                )
            }.isSuccess
            println("activation[" + project.path + "]=" + activation)
        """.trimIndent()
    }

    private fun loaderOf(output: String, path: String): String =
        Regex("kgp-loader\\[" + Regex.escape(path) + "]=(-?\\d+)").find(output)?.groupValues?.get(1)
            ?: error("No Kotlin loader printed for $path in:\n$output")

    @Test
    fun `two modules naming the Kotlin plugin without a version share one copy of it`() {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings(
                """
                plugins { id("$PLUGIN_ID") }
                rootProject.name = "classpath-fixture"
                include("a", "b")
                """.trimIndent()
            )
            .withBuildScript("")
            .withSubproject("a", "plugins { id(\"org.jetbrains.kotlin.multiplatform\") }\nkotlin { jvm() }\n$PROBE")
            .withSubproject("b", "plugins { id(\"org.jetbrains.kotlin.multiplatform\") }\nkotlin { jvm() }\n$PROBE")

        val result = fixture.build(":a:help", ":b:help")

        assertThat(loaderOf(result.output, ":a")).isEqualTo(loaderOf(result.output, ":b"))
        assertThat(result.output).contains("activation[:a]=true").contains("activation[:b]=true")
    }

    @Test
    fun `the Compose compiler and serialization plugins resolve without a version too`() {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings(
                """
                plugins { id("$PLUGIN_ID") }
                rootProject.name = "classpath-fixture"
                """.trimIndent()
            )
            .withBuildScript(
                """
                plugins {
                    id("org.jetbrains.kotlin.multiplatform")
                    id("org.jetbrains.kotlin.plugin.compose")
                    id("org.jetbrains.kotlin.plugin.serialization")
                }
                """.trimIndent()
            )

        val result = fixture.help()

        assertThat(result.output).contains("BUILD SUCCESSFUL")
    }
}
