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

import com.diffplug.spotless.FormatterFunc
import com.diffplug.spotless.FormatterStep
import java.io.Serializable

/**
 * A pair of Spotless formatter steps that keep the Eclipse JDT formatter
 * away from the body of a Javadoc {@code {@snippet}} that is not Java.
 *
 * The Eclipse JDT formatter tokenizes every snippet body as Java and
 * ignores the JEP 413 {@code lang} attribute. A properties or shell
 * snippet holding a path pattern that ends in a slash and a double-star
 * glob therefore opens a Java comment there that runs to the enclosing
 * Javadoc's terminator; the formatter then splits that terminator and
 * reformats the rest of the file as comment text, leaving a file that no
 * longer compiles.
 *
 * [shield] runs before the Eclipse step: inside every snippet whose
 * {@code lang} is not {@code java}, it writes each {@code /} as U+2215
 * DIVISION SLASH, which no Java token contains, so no comment delimiter
 * reaches the tokenizer. An HTML entity would not do: Eclipse decodes
 * entities in snippet code before it tokenizes it. [restore] runs after
 * the Eclipse step: it writes each U+2215 back as {@code /} and undoes the
 * spaces Eclipse puts around the attribute's {@code =}. A snippet without a
 * {@code lang} attribute is Java and is left alone.
 *
 * @see <a href="https://bugs.eclipse.org/bugs/show_bug.cgi?id=579346">Eclipse bug 579346</a>
 */
class SnippetShieldFormatterStep private constructor(private val shielding: Boolean) : Serializable {

    companion object {
        private const val serialVersionUID: Long = 1L

        private const val SNIPPET_START = "{@snippet"
        private const val SLASH = "/"
        private const val DIVISION_SLASH = "\u2215"
        private const val JAVA = "java"

        private val LANG_ATTRIBUTE = Regex("""\blang\s*=\s*"?([A-Za-z0-9_+-]+)"?""")
        private val SPACED_LANG_ATTRIBUTE = Regex("""\blang\s+=\s+""")

        /**
         * The step escaping every {@code /} in the body of a snippet that is
         * not Java; it must run before the Eclipse step.
         */
        @JvmStatic
        fun shield(): FormatterStep = create("SnippetShieldFormatterStep", shielding = true)

        /**
         * The step writing the escaped {@code /} back and tidying the
         * {@code lang} attribute; it must run after the Eclipse step.
         */
        @JvmStatic
        fun restore(): FormatterStep = create("SnippetRestoreFormatterStep", shielding = false)

        private fun create(name: String, shielding: Boolean): FormatterStep =
            FormatterStep.create(name, SnippetShieldFormatterStep(shielding), SnippetShieldFormatterStep::toFormatter)
    }

    fun toFormatter(): FormatterFunc = FormatterFunc { input ->
        if (input.contains(SNIPPET_START)) rewriteForeignSnippets(input) else input
    }

    private fun rewriteForeignSnippets(input: String): String {
        val result = StringBuilder(input.length)
        var cursor = 0

        while (cursor < input.length) {
            val start = input.indexOf(SNIPPET_START, cursor)
            val colon = if (start == -1) -1 else input.indexOf(':', start)
            val end = if (colon == -1) -1 else findMatchingClose(input, start)
            if (end == -1 || colon > end) {
                result.append(input, cursor, input.length)
                break
            }
            val header = input.substring(start, colon)
            val body = input.substring(colon, end + 1)
            result.append(input, cursor, start)
            if (isForeign(header)) {
                result.append(rewriteHeader(header)).append(rewriteBody(body))
            } else {
                result.append(header).append(body)
            }
            cursor = end + 1
        }
        return result.toString()
    }

    private fun isForeign(header: String): Boolean {
        val lang = LANG_ATTRIBUTE.find(header)?.groupValues?.get(1) ?: return false
        return !lang.equals(JAVA, ignoreCase = true)
    }

    private fun rewriteHeader(header: String): String =
        if (shielding) header else header.replace(SPACED_LANG_ATTRIBUTE, "lang=")

    private fun rewriteBody(body: String): String =
        if (shielding) body.replace(SLASH, DIVISION_SLASH) else body.replace(DIVISION_SLASH, SLASH)

    private fun findMatchingClose(input: String, start: Int): Int {
        var depth = 0
        for (i in start until input.length) {
            when (input[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }
}
