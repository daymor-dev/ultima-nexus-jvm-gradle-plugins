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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The web plugin's options, through a real Gradle build of a wasm module (TestKit, plugin classpath injected).
 * Nothing here compiles Kotlin; the generators are tasks of their own. The icon test resolves Batik from Maven Central.
 */
class WebPluginOptionsTest {

    @TempDir
    lateinit var tempDir: File

    private companion object {

        const val BUILD = """
            plugins {
                id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform")
                id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-wasm-web")
            }
        """

        const val SVG =
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">""" +
                """<rect width="100" height="100" fill="#2B1B7E"/><circle cx="50" cy="50" r="30" fill="#FFFFFF"/></svg>"""
    }

    private fun fixture(vararg properties: Pair<String, String>) =
        GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"web-fixture\"")
            .withBuildScript(BUILD)
            .withProperties("ultimaNexusJvm.multiplatform.targets" to "wasmJs", *properties)

    private fun generated(path: String) = File(tempDir, "build/generated/$path")

    @Test
    fun `the sign-in callback page is generated beside the bundle when asked for`() {
        val fixture = fixture("ultimaNexusJvm.web.oauthCallback" to "true", "ultimaNexusJvm.web.title" to "Tickets")

        val result = fixture.build("generateOAuthCallbackPage")

        assertThat(result.taskSucceeded(":generateOAuthCallbackPage")).isTrue()
        assertThat(generated("web-oauth/oauth2-callback.html").readText())
            .contains("new BroadcastChannel(\"federated-sign-in\")")
            .contains("<title>Tickets</title>")
    }

    @Test
    fun `no callback page task exists unless asked for`() {
        val result = fixture().build("tasks", "--all")

        assertThat(result.output).doesNotContain("generateOAuthCallbackPage").doesNotContain("generateWebIcons")
    }

    @Test
    fun `an invalid proxy context fails the build with the property named`() {
        val result = fixture("ultimaNexusJvm.web.devProxyContext" to "/api/*").buildAndFail("generateWebIndexPage")

        assertThat(result.output).contains("ultimaNexusJvm.web.devProxyContext")
    }

    @Test
    fun `a font that escapes the page fails the build with the property named`() {
        val result = fixture("ultimaNexusJvm.web.fonts" to "../secret.ttf").buildAndFail("generateWebIndexPage")

        assertThat(result.output).contains("ultimaNexusJvm.web.fonts")
    }

    @Test
    fun `a preloaded font is declared with its media type`() {
        fixture("ultimaNexusJvm.web.fonts" to "fonts/Face.ttf").build("generateWebIndexPage")

        assertThat(generated("web/index.html").readText())
            .contains("<link rel=\"preload\" href=\"fonts/Face.ttf\" as=\"font\" type=\"font/ttf\" crossorigin>")
    }

    @Test
    fun `one svg yields the favicon files and the page head links to them`() {
        val fixture = fixture(
            "ultimaNexusJvm.icons.source" to "icon.svg",
            "ultimaNexusJvm.icons.backgroundColor" to "#2B1B7E",
            "ultimaNexusJvm.icons.name" to "Tickets",
        ).withSourceFile("icon.svg", SVG)

        val result = fixture.build("generateWebIcons", "generateWebIndexPage")

        assertThat(result.taskSucceeded(":generateWebIcons")).isTrue()
        assertThat(generated("icons/web/favicon-32.png")).exists()
        assertThat(generated("icons/web/favicon.ico")).exists()
        assertThat(generated("icons/web/manifest.webmanifest").readText()).contains("\"name\": \"Tickets\"")
        assertThat(generated("web/index.html").readText())
            .contains("<link rel=\"icon\" href=\"favicon.svg\" type=\"image/svg+xml\">")
            .contains("<link rel=\"manifest\" href=\"manifest.webmanifest\">")
            .contains("<link rel=\"apple-touch-icon\" href=\"apple-touch-icon.png\">")
            .contains("<meta name=\"theme-color\" content=\"#2B1B7E\">")
    }

    @Test
    fun `an explicit web icon property wins over the generated links`() {
        val fixture = fixture(
            "ultimaNexusJvm.icons.source" to "icon.svg",
            "ultimaNexusJvm.web.icon" to "mine.png",
            "ultimaNexusJvm.web.manifest" to "mine.webmanifest",
        ).withSourceFile("icon.svg", SVG)

        fixture.build("generateWebIndexPage")

        assertThat(generated("web/index.html").readText())
            .contains("href=\"mine.png\"").contains("href=\"mine.webmanifest\"")
            .doesNotContain("href=\"favicon.svg\"")
    }
}
