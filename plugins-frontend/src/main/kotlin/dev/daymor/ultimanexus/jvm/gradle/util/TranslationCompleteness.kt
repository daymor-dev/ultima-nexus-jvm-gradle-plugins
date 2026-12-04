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

package dev.daymor.ultimanexus.jvm.gradle.util

import java.io.File
import java.util.Properties

/**
 * Compares a language's message bundle against the keys a build produced.
 *
 * Usable on any project: what counts as "the keys that should exist" is a set of
 * files handed in, not a path this object knows. A project that generates a
 * translation template points at it; one that keeps a hand-written reference bundle
 * points at that instead.
 *
 * A key source may be a properties file or a Kotlin source file holding the
 * catalogue as a map. The second exists because a multiplatform app cannot keep its
 * words in a properties bundle at all — Android has `strings.xml`, iOS has
 * `.strings`, the browser has neither — so such an app holds them as data, and a
 * gate that can only read properties files silently measures nothing on exactly the
 * surface where every visible word lives.
 *
 * Reports rather than throws, so a caller decides whether an incomplete translation
 * is a warning during development or a failure in CI.
 */
object TranslationCompleteness {

    /** What a single language is missing, and what it defines that nothing expects. */
    data class Report(val language: String, val missing: List<String>, val unknown: List<String>) {

        /** Whether the language covers every expected key. */
        val complete: Boolean get() = missing.isEmpty()
    }

    /**
     * Reads the keys a properties file declares.
     *
     * Read as UTF-8 rather than through `Properties.load(InputStream)`, which is
     * defined as ISO-8859-1 and would mangle every non-Latin translation.
     */
    fun keysOf(file: File): Set<String> {
        if (!file.isFile) {
            return emptySet()
        }

        if (file.extension == KOTLIN_EXTENSION) {
            return kotlinKeysOf(file)
        }
        val properties = Properties()
        file.reader(Charsets.UTF_8).use(properties::load)
        return properties.stringPropertyNames()
    }

    /**
     * Reads the keys a Kotlin catalogue declares as `"some.key" to "text"` pairs.
     *
     * Matched textually rather than parsed: a Gradle plugin that embedded a Kotlin
     * compiler to read a map literal would cost more than the check is worth, and the
     * pair syntax a catalogue uses is stable. A key is required to look like a message
     * key — dot-separated identifier segments — so an unrelated `to` pair in the same
     * file is not mistaken for one.
     */
    private fun kotlinKeysOf(file: File): Set<String> =
        KOTLIN_ENTRY.findAll(file.readText(Charsets.UTF_8))
            .map { match -> match.groupValues[1] }
            .toSet()

    /**
     * Reads the message keys a Kotlin source file declares, whatever syntax it uses.
     *
     * A catalogue writes them as `"a.b.c" to "text"` pairs; a word enum passes them as plain
     * constructor arguments (`WORD("English", "a.b.c", …)`). Both are message keys, so both are read
     * — matched on the shape of a key rather than on its surroundings, which is what lets one
     * configuration name a whole source set as the key source.
     *
     * @param  file      the Kotlin file to read.
     * @param  namespace the prefix a key must carry to be one, so an unrelated dotted string is not
     *                   mistaken for a message key. Empty reads every dotted string.
     * @return           the keys it declares.
     */
    fun messageKeysOf(file: File, namespace: String): Set<String> {
        if (!file.isFile) {
            return emptySet()
        }
        return DOTTED_LITERAL.findAll(file.readText(Charsets.UTF_8))
            .map { match -> match.groupValues[1] }
            .filter { key -> namespace.isEmpty() || key.startsWith("$namespace.") }
            .toSet()
    }

    /**
     * Compares each language a Kotlin catalogue declares against [expectedKeys].
     *
     * A multiplatform application keeps its words as data rather than in bundles, because no one
     * resource mechanism reaches every target it builds for. Its languages are therefore maps in one
     * file rather than one file per language, so they are read here instead of by listing a
     * directory. Each `val <NAME>: Map<String, String>` is one language, named by the val.
     *
     * @param catalogue    the Kotlin file holding one map per language.
     * @param expectedKeys every key a language is expected to translate.
     * @return             one report per language the catalogue declares.
     */
    fun reportCatalogue(catalogue: File, expectedKeys: Set<String>): List<Report> {
        if (!catalogue.isFile || expectedKeys.isEmpty()) {
            return emptyList()
        }
        val text = catalogue.readText(Charsets.UTF_8)
        val languages = CATALOGUE_MAP.findAll(text).toList()

        return languages.mapIndexed { index, match ->
            val end = languages.getOrNull(index + 1)?.range?.first ?: text.length
            val declared = KOTLIN_ENTRY.findAll(text.substring(match.range.first, end))
                .map { entry -> entry.groupValues[1] }
                .toSet()
            Report(
                match.groupValues[1].lowercase(),
                (expectedKeys - declared).sorted(),
                (declared - expectedKeys).sorted(),
            )
        }
    }

    /**
     * Compares every `<basename>_<language>.properties` beside [reference] against
     * the keys [reference] and [extraExpected] declare.
     *
     * The default-language file itself is skipped: it is the reference, so measuring
     * it against itself always says "complete" and says nothing useful.
     */
    fun report(reference: File, extraExpected: Collection<File>, basename: String): List<Report> {
        val expected = keysOf(reference) + extraExpected.flatMap(::keysOf)

        if (expected.isEmpty()) {
            return emptyList()
        }
        val directory = reference.parentFile ?: return emptyList()
        val pattern = Regex("^" + Regex.escape(basename) + "_([A-Za-z0-9_-]+)\\.properties$")

        return directory.listFiles().orEmpty().asSequence()
            .mapNotNull { file -> pattern.find(file.name)?.let { match -> match.groupValues[1] to file } }
            .sortedBy { (language, _) -> language }
            .map { (language, file) ->
                val declared = keysOf(file)
                Report(language, (expected - declared).sorted(), (declared - expected).sorted())
            }
            .toList()
    }

    /** The lines a build prints for [reports], empty when every language is complete. */
    fun describe(reports: List<Report>): List<String> = reports.filterNot(Report::complete).map { report ->
        "  ${report.language}: ${report.missing.size} untranslated key(s) — " +
            report.missing.take(MAX_LISTED).joinToString(", ") +
            if (report.missing.size > MAX_LISTED) ", …" else ""
    }

    /** How many keys a message names before it elides the rest. */
    private const val MAX_LISTED = 5

    /** The extension of a catalogue held as Kotlin source rather than as a bundle. */
    private const val KOTLIN_EXTENSION = "kt"

    /** Any dotted string literal, the shape every message key has. */
    private val DOTTED_LITERAL = Regex(""""([A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)"""")

    /** A `val LANGUAGE: Map<String, String>` declaration opening one language of a catalogue. */
    private val CATALOGUE_MAP = Regex("""val\s+([A-Za-z_][A-Za-z0-9_]*)\s*:\s*Map<String,\s*String>""")

    /** A `"a.b.c" to "text"` entry of a Kotlin catalogue map. */
    private val KOTLIN_ENTRY = Regex(""""([A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)"\s+to\s+"""")
}
