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

import dev.daymor.ultimanexus.jvm.gradle.util.TranslationCompleteness
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TranslationCompletenessTest {

    @TempDir
    lateinit var directory: File

    private fun write(name: String, vararg lines: String): File =
        File(directory, name).apply { writeText(lines.joinToString("\n"), Charsets.UTF_8) }

    @Test
    fun `reports a language that covers every key as complete`() {
        write("messages.properties", "a=A", "b=B")
        write("messages_fr.properties", "a=Ah", "b=Bé")

        val reports = TranslationCompleteness.report(File(directory, "messages.properties"), emptyList(), "messages")

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.language).isEqualTo("fr")
            assertThat(report.complete).isTrue()
        })
    }

    @Test
    fun `names every key a language does not translate`() {
        write("messages.properties", "a=A", "b=B", "c=C")
        write("messages_ja.properties", "a=ア")

        val reports = TranslationCompleteness.report(File(directory, "messages.properties"), emptyList(), "messages")

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.missing).containsExactly("b", "c")
            assertThat(report.complete).isFalse()
        })
    }

    @Test
    fun `expects the keys a generated source contributes too`() {
        write("messages.properties", "a=A")
        val generated = write("template.properties", "generated.key=Generated")
        write("messages_fr.properties", "a=Ah")

        val reports = TranslationCompleteness.report(
            File(directory, "messages.properties"),
            listOf(generated),
            "messages",
        )

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.missing).containsExactly("generated.key")
        })
    }

    @Test
    fun `expects the keys a kotlin catalogue contributes`() {
        write("messages.properties", "a=A")
        val catalogue = write(
            "Translations.kt",
            "private val FRENCH: Map<String, String> = mapOf(",
            """    "app.title" to "Titre",""",
            """    "app.action.save" to "Enregistrer",""",
            ")",
        )
        write("messages_fr.properties", "a=Ah")

        val reports = TranslationCompleteness.report(
            File(directory, "messages.properties"),
            listOf(catalogue),
            "messages",
        )

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.missing).containsExactly("app.action.save", "app.title")
        })
    }

    @Test
    fun `ignores a kotlin pair whose left side is not a message key`() {
        write("messages.properties", "a=A")
        val catalogue = write(
            "Translations.kt",
            """val pairs = listOf("plain" to "no dots", 1 to "numeric")""",
            """val words = mapOf("app.title" to "Titre")""",
        )
        write("messages_fr.properties", "a=Ah", "app.title=Titre")

        val reports = TranslationCompleteness.report(
            File(directory, "messages.properties"),
            listOf(catalogue),
            "messages",
        )

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.complete).isTrue()
        })
    }

    @Test
    fun `measures every language a kotlin catalogue declares`() {
        val catalogue = write(
            "Translations.kt",
            "private val FRENCH: Map<String, String> = mapOf(",
            """    "app.title" to "Titre",""",
            """    "app.save" to "Enregistrer",""",
            ")",
            "private val JAPANESE: Map<String, String> = mapOf(",
            """    "app.title" to "タイトル",""",
            ")",
        )

        val reports = TranslationCompleteness.reportCatalogue(catalogue, setOf("app.title", "app.save"))

        assertThat(reports).hasSize(2)
        assertThat(reports.first { it.language == "french" }.complete).isTrue()
        assertThat(reports.first { it.language == "japanese" }.missing).containsExactly("app.save")
    }

    @Test
    fun `reports nothing for a catalogue when no key is expected`() {
        val catalogue = write(
            "Translations.kt",
            "private val FRENCH: Map<String, String> = mapOf(",
            """    "app.title" to "Titre",""",
            ")",
        )

        assertThat(TranslationCompleteness.reportCatalogue(catalogue, emptySet())).isEmpty()
    }

    @Test
    fun `reports a key a language defines that nothing expects`() {
        write("messages.properties", "a=A")
        write("messages_fr.properties", "a=Ah", "stale.key=Obsolete")

        val reports = TranslationCompleteness.report(File(directory, "messages.properties"), emptyList(), "messages")

        assertThat(reports).singleElement().satisfies({ report ->
            assertThat(report.unknown).containsExactly("stale.key")
            assertThat(report.complete).isTrue()
        })
    }

    @Test
    fun `skips the default-language bundle itself`() {
        write("messages.properties", "a=A")

        val reports = TranslationCompleteness.report(File(directory, "messages.properties"), emptyList(), "messages")

        assertThat(reports).isEmpty()
    }

    @Test
    fun `reads non-latin values without mangling them`() {
        write("messages.properties", "a=A")
        write("messages_ja.properties", "a=問題が発生しました")

        val keys = TranslationCompleteness.keysOf(File(directory, "messages_ja.properties"))

        assertThat(keys).containsExactly("a")
        assertThat(File(directory, "messages_ja.properties").readText(Charsets.UTF_8)).contains("問題が発生しました")
    }

    @Test
    fun `reports nothing when no reference bundle exists`() {
        val reports = TranslationCompleteness.report(File(directory, "absent.properties"), emptyList(), "messages")

        assertThat(reports).isEmpty()
    }

    @Test
    fun `describes only the incomplete languages`() {
        write("messages.properties", "a=A", "b=B")
        write("messages_fr.properties", "a=Ah", "b=Bé")
        write("messages_ja.properties", "a=ア")

        val described = TranslationCompleteness.describe(
            TranslationCompleteness.report(File(directory, "messages.properties"), emptyList(), "messages"),
        )

        assertThat(described).singleElement().asString().contains("ja").contains("b")
    }
}
