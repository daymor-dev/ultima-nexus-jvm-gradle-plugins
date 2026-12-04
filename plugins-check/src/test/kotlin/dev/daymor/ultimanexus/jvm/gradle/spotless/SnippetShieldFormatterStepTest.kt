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

package dev.daymor.ultimanexus.jvm.gradle.spotless

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class SnippetShieldFormatterStepTest {

    @TempDir
    lateinit var tempDir: File

    private val propertiesSnippet = """
        /**
         * {@snippet lang=properties :
         * ultima-nexus.rate-limit.routes.auth.paths = /api/auth/**
         * }
         */
    """.trimIndent()

    private val shieldedSnippet = """
        /**
         * {@snippet lang=properties :
         * ultima-nexus.rate-limit.routes.auth.paths = ∕api∕auth∕**
         * }
         */
    """.trimIndent()

    private fun shield(input: String): String =
        SnippetShieldFormatterStep.shield().format(input, File(tempDir, "Test.java"))!!

    private fun restore(input: String): String =
        SnippetShieldFormatterStep.restore().format(input, File(tempDir, "Test.java"))!!

    @Test
    fun `escapes every slash in the body of a snippet that is not java`() {
        assertThat(shield(propertiesSnippet)).isEqualTo(shieldedSnippet)
    }

    @Test
    fun `writes the escaped slashes back`() {
        assertThat(restore(shieldedSnippet)).isEqualTo(propertiesSnippet)
    }

    @Test
    fun `undoes the spaces the formatter puts around the lang attribute`() {
        val formatted = shieldedSnippet.replace("lang=properties", "lang = properties")

        assertThat(restore(formatted)).isEqualTo(propertiesSnippet)
    }

    @Test
    fun `leaves a snippet without a lang attribute alone`() {
        val java = """
            /**
             * {@snippet :
             * final String path = "/api/**"; // a Java snippet
             * }
             */
        """.trimIndent()

        assertThat(shield(java)).isEqualTo(java)
    }

    @Test
    fun `leaves a snippet declared as java alone`() {
        val java = propertiesSnippet.replace("lang=properties", "lang=java")

        assertThat(shield(java)).isEqualTo(java)
    }

    @Test
    fun `leaves the text around a foreign snippet alone`() {
        val input = "/** See /docs. */\nclass A {}\n$propertiesSnippet\nclass B {} // /tail\n"

        assertThat(shield(input)).isEqualTo(input.replace(propertiesSnippet, shieldedSnippet))
    }

    @Test
    fun `returns a source without snippets unchanged`() {
        val input = "class A { /* a/b */ }\n"

        assertThat(restore(shield(input))).isEqualTo(input)
    }
}
