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

package dev.daymor.ultimanexus.jvm.gradle.web

/**
 * The font files a web application preloads.
 *
 * Compose on WebAssembly has no system fonts, so a covering face ships with the application and is preloaded to be there
 * before the first frame. The names end up in `href` attributes of the generated page, so they are validated to be plain
 * relative paths of a font file: no scheme, no host, no parent directory.
 */
object WebFonts {

    private val PATH = Regex("[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)*")

    private val TYPES = mapOf(
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
    )

    /**
     * Parses the comma-separated font list.
     *
     * @param raw the configured value; blank means no font.
     * @return the distinct relative paths in the order given.
     * @throws IllegalArgumentException for an entry that is not a relative path to a `ttf`, `otf`, `woff` or `woff2` file.
     */
    fun parse(raw: String?): List<String> =
        raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().onEach { entry ->
            require(PATH.matches(entry) && !entry.split('/').any { it == ".." || it == "." }) {
                "ultimaNexusJvm.web.fonts entry '$entry' must be a relative path such as fonts/Face.ttf " +
                    "(no scheme, host or parent directory)."
            }
            require(mediaType(entry) != null) {
                "ultimaNexusJvm.web.fonts entry '$entry' must end in .ttf, .otf, .woff or .woff2."
            }
        }

    /**
     * The media type a preload hint declares, so the browser skips a format it cannot decode.
     *
     * @param file a font file path.
     * @return the type, or `null` for an extension that is not a font.
     */
    fun mediaType(file: String): String? = TYPES[file.substringAfterLast('.', "").lowercase()]
}
