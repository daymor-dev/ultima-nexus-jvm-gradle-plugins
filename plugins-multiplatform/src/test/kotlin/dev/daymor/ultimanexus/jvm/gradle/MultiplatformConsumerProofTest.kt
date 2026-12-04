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
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The proof that matters for the multiplatform settings plugin: a consumer build that resolves the PUBLISHED
 * artefact from Maven Local, the way a stranger does, and not the classpath TestKit injects.
 *
 * It runs only when a temporary plugin version is named, so an ordinary `test` never needs the network or a
 * published artefact:
 *
 * ```
 * ./gradlew publishToMavenLocal -Pversion=1.0.0-consumerproof   (in plugins-core, -base, -check, -multiplatform)
 * ./gradlew :plugins-multiplatform:test --tests '*MultiplatformConsumerProofTest' -PconsumerProofVersion=1.0.0-consumerproof
 * ```
 *
 * It resolves the Kotlin Gradle plugin and the Android Gradle plugin from the repositories below, so it needs
 * network access; it needs no Android SDK, because it only loads classes.
 */
class MultiplatformConsumerProofTest {

    @TempDir
    lateinit var tempDir: File

    private companion object {

        const val PLUGIN_ID = "dev.daymor.ultimanexus.jvm.gradle.feature.multiplatform-classpath"

        /** The Kotlin version the control build declares itself; any released one shows the same scoping. */
        const val CONTROL_KOTLIN = "2.4.0"

        val REPOSITORIES = """
            repositories {
                mavenLocal()
                gradlePluginPortal()
                google()
                mavenCentral()
            }
        """.trimIndent()

        const val ICON_SVG =
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">""" +
                """<rect width="100" height="100" fill="#2B1B7E"/><circle cx="50" cy="50" r="30" fill="#FFFFFF"/></svg>"""

        const val WELL_FORMED = "kotlin { jvm() }"

        val VERSIONED_KOTLIN_ONLY = """plugins { id("org.jetbrains.kotlin.multiplatform") version "$CONTROL_KOTLIN" }"""

        val VERSIONED_KOTLIN_AND_COMPOSE = """
            plugins {
                id("org.jetbrains.kotlin.multiplatform") version "$CONTROL_KOTLIN"
                id("org.jetbrains.kotlin.plugin.compose") version "$CONTROL_KOTLIN"
            }
        """.trimIndent()

        const val UNVERSIONED_KOTLIN_ONLY = """plugins { id("org.jetbrains.kotlin.multiplatform") }"""

        val UNVERSIONED_KOTLIN_AND_COMPOSE = """
            plugins {
                id("org.jetbrains.kotlin.multiplatform")
                id("org.jetbrains.kotlin.plugin.compose")
            }
        """.trimIndent()

        val PROBE = """
            println(
                "kgp-loader[" + project.path + "]=" +
                    System.identityHashCode(org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension::class.java.classLoader)
            )
        """.trimIndent()
    }

    private val version: String = System.getProperty("ultimanexus.consumerProof.version", "")

    private fun loaderOf(output: String, path: String): String =
        Regex("kgp-loader\\[" + Regex.escape(path) + "]=(-?\\d+)").find(output)?.groupValues?.get(1)
            ?: error("No Kotlin loader printed for $path in:\n$output")

    /** A runner without TestKit's plugin classpath: only what Maven Local and the repositories hold is visible. */
    private fun consumerRunner(vararg tasks: String): GradleRunner =
        GradleRunner.create()
            .withProjectDir(tempDir)
            .withArguments(*tasks, "--stacktrace")
            .forwardOutput()

    @Test
    fun `without the settings plugin sibling modules with different plugin sets each load their own Kotlin plugin, which is the original defect`() {
        assumeTrue(version.isNotBlank()) { "set -PconsumerProofVersion to run the consumer proof" }
        GradleProjectFixture(tempDir)
            .withSettings("pluginManagement { $REPOSITORIES }\nrootProject.name = \"control\"\ninclude(\"a\", \"b\")")
            .withBuildScript("")
            .withSubproject("a", "$VERSIONED_KOTLIN_ONLY\n$WELL_FORMED\n$PROBE")
            .withSubproject("b", "$VERSIONED_KOTLIN_AND_COMPOSE\n$WELL_FORMED\n$PROBE")

        val result = consumerRunner(":a:help", ":b:help").build()

        assertThat(loaderOf(result.output, ":a"))
            .`as`("if this fails Gradle now shares the scope itself and the settings plugin can be retired")
            .isNotEqualTo(loaderOf(result.output, ":b"))
    }

    @Test
    fun `with the settings plugin the published artefact gives sibling modules with different plugin sets one copy and no root workaround`() {
        assumeTrue(version.isNotBlank()) { "set -PconsumerProofVersion to run the consumer proof" }
        GradleProjectFixture(tempDir)
            .withSettings(
                """
                pluginManagement { $REPOSITORIES }
                plugins { id("$PLUGIN_ID") version "$version" }
                rootProject.name = "proof"
                include("a", "b")
                """.trimIndent()
            )
            .withBuildScript("")
            .withSubproject("a", "$UNVERSIONED_KOTLIN_ONLY\n$WELL_FORMED\n$PROBE")
            .withSubproject("b", "$UNVERSIONED_KOTLIN_AND_COMPOSE\n$WELL_FORMED\n$PROBE")

        val result = consumerRunner(":a:help", ":b:help").build()

        assertThat(loaderOf(result.output, ":a")).isEqualTo(loaderOf(result.output, ":b"))
    }

    @Test
    fun `the Android plugin and the activation framework share a loader, so no root buildscript line is needed`() {
        assumeTrue(version.isNotBlank()) { "set -PconsumerProofVersion to run the consumer proof" }
        GradleProjectFixture(tempDir)
            .withSettings(
                """
                pluginManagement { $REPOSITORIES }
                plugins { id("$PLUGIN_ID") version "$version" }
                rootProject.name = "proof"
                """.trimIndent()
            )
            .withBuildScript(
                """
                val activation = Class.forName(
                    "javax.activation.DataSource",
                    false,
                    com.android.build.api.dsl.ApplicationExtension::class.java.classLoader,
                )
                println("activation=" + activation.name)
                """.trimIndent()
            )

        val result = consumerRunner("help").build()

        assertThat(result.output).contains("activation=javax.activation.DataSource")
    }

    @Test
    fun `an Android application configured only by properties gets its manifest, network config and icons`() {
        assumeTrue(version.isNotBlank()) { "set -PconsumerProofVersion to run the consumer proof" }
        val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")

        assumeTrue(sdk != null && File(sdk).isDirectory) { "an Android SDK (ANDROID_HOME) is needed to configure an Android application" }
        GradleProjectFixture(tempDir)
            .withSettings(
                """
                pluginManagement { $REPOSITORIES }
                plugins { id("$PLUGIN_ID") version "$version" }
                rootProject.name = "proof"
                include("app")
                """.trimIndent()
            )
            .withBuildScript("")
            .withSourceFile("app/icon.svg", ICON_SVG)
            .withSourceFile(
                "app/gradle.properties",
                """
                ultimaNexusJvm.android.applicationId=com.example.proof
                ultimaNexusJvm.android.shell=Proof
                ultimaNexusJvm.android.shell.auth=true
                ultimaNexusJvm.android.redirectUri=com.example.proof:/oauth2redirect
                ultimaNexusJvm.android.cleartextHosts=localhost,10.0.2.2
                ultimaNexusJvm.android.baseUrl=http://localhost:8080/api
                ultimaNexusJvm.android.theme=Material.Light.NoActionBar
                ultimaNexusJvm.android.windowBackground=#2B1B7E
                ultimaNexusJvm.icons.source=icon.svg
                """.trimIndent()
            )
            .withSubproject(
                "app",
                """
                plugins {
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.android-application")
                    id("org.jetbrains.kotlin.plugin.compose")
                }
                """.trimIndent()
            )

        val result = consumerRunner(
            ":app:generateAndroidManifest", ":app:generateAndroidNetworkSecurityConfig", ":app:generateAndroidIcons",
            ":app:generateAndroidTheme",
        ).build()
        val manifest = File(tempDir, "app/build/generated/android/manifest/AndroidManifest.xml").readText()

        assertThat(result.output).contains("BUILD SUCCESSFUL")
        assertThat(manifest).contains("android:name=\".ProofApplication\"")
            .contains("android:name=\".AuthRedirectActivity\"")
            .contains("android:scheme=\"com.example.proof\"")
            .contains("android:networkSecurityConfig=\"@xml/network_security_config\"")
            .contains("android:icon=\"@mipmap/ic_launcher\"")
            .contains("android:theme=\"@style/Theme.UltimaNexus\"")
        assertThat(File(tempDir, "app/build/generated/android/network-security/xml/network_security_config.xml").readText())
            .contains("<domain includeSubdomains=\"false\">localhost</domain>")
        assertThat(File(tempDir, "app/build/generated/android/theme/values/ultima_nexus_theme.xml").readText())
            .contains("parent=\"@android:style/Theme.Material.Light.NoActionBar\"").contains("#2B1B7E")
        assertThat(File(tempDir, "app/build/generated/icons/android-res/mipmap-xxxhdpi/ic_launcher.png")).exists()
    }
}

