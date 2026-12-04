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

package dev.daymor.ultimanexus.jvm.gradle.icons

/**
 * Checks an SVG before it is handed to the rasteriser.
 *
 * The file is the project's own, but a build should still not execute or fetch anything because an SVG says so. The
 * rasteriser is configured to run no script and load no external resource (Batik's `KEY_EXECUTE_ONLOAD` and
 * `KEY_ALLOW_EXTERNAL_RESOURCES`); this refuses the constructs up front as well, with a message that names the
 * property, so a bad file fails the build instead of rendering something different on another machine.
 */
object SvgPreflight {

    /** Largest SVG accepted. A logo is a few kilobytes; megabytes mean an embedded raster or a mistake. */
    const val MAX_BYTES: Int = 2 * 1024 * 1024

    private val FORBIDDEN = listOf(
        Regex("<!DOCTYPE", RegexOption.IGNORE_CASE) to "a DOCTYPE (entity expansion)",
        Regex("<!ENTITY", RegexOption.IGNORE_CASE) to "an entity declaration",
        Regex("<script", RegexOption.IGNORE_CASE) to "a script element",
        Regex("<foreignObject", RegexOption.IGNORE_CASE) to "a foreignObject element",
        Regex("\\son[a-z]+\\s*=", RegexOption.IGNORE_CASE) to "an event handler attribute",
        Regex("""(?:xlink:)?href\s*=\s*["']\s*(?!#|data:)""", RegexOption.IGNORE_CASE) to "a reference to an external file or URL",
        Regex("""url\(\s*["']?\s*(?!#|data:)""", RegexOption.IGNORE_CASE) to "a url() reference to an external file or URL",
        Regex("@import", RegexOption.IGNORE_CASE) to "a CSS import",
    )

    /**
     * Validates the SVG text.
     *
     * @param content the file content.
     * @param property the property that named the file, for the message.
     * @throws IllegalArgumentException naming the first forbidden construct, or a file that is empty, too large or not SVG.
     */
    fun check(content: ByteArray, property: String) {
        require(content.isNotEmpty() && content.size <= MAX_BYTES) { "$property must be a file of 1 byte to ${MAX_BYTES / 1024} KiB." }

        val text = String(content, Charsets.UTF_8)

        require(text.contains("<svg")) { "$property is not an SVG document (no <svg> element)." }
        FORBIDDEN.forEach { (pattern, what) ->
            require(!pattern.containsMatchIn(text)) { "$property contains $what, which the icon generator refuses. Remove it or flatten the SVG." }
        }
    }
}
