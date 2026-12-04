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
 * Renders the page that loads a WebAssembly application.
 *
 * A `wasmJs` target configured with `browser()` and `binaries.executable()`
 * compiles and bundles, but produces no page to open: without an `index.html`
 * naming the generated script there is nothing for a browser to load, so the
 * build succeeds and the application cannot be run. That page has no
 * per-project content beyond a title and the bundle's file name, which is
 * exactly the shape a convention should supply.
 *
 * The page carries a **container `div`**, not a canvas: `ComposeViewport`, the
 * current entry point, creates the canvas itself inside a container it is given.
 * Its predecessor took a canvas id and injected the page CSS; this one does
 * neither, so the styles below are required rather than cosmetic — without them
 * the canvas does not track the window and the application renders at its
 * initial size in the corner of the page.
 *
 * It can also **preload fonts**, which is not cosmetic on this target. Compose
 * on WebAssembly draws through Skia with a small bundled Latin set and no access
 * to system fonts, so any non-Latin text — Japanese, Chinese, Korean, Cyrillic,
 * Greek, Arabic — renders as replacement boxes until a face covering it is
 * loaded. Naming the file here emits a `<link rel="preload">`, so the browser
 * fetches it in parallel with the bundle and it is available to the application
 * before the first frame rather than after it.
 *
 * ```kotlin
 * val html = WebApplicationPage.render("Sample App", "app-web.js", listOf("fonts/NotoSansCJKjp.otf"))
 * ```
 */
object WebApplicationPage {

    /**
     * The element id a Compose web application mounts into.
     *
     * `ComposeViewport(viewportContainerId = …)` must be given this exact value,
     * or it finds no container and the page stays blank with nothing logged.
     */
    const val CONTAINER_ID: String = "composeApp"

    /**
     * The page, as HTML.
     *
     * @param title the document title, shown in the browser tab.
     * @param scriptFileName the generated bundle's file name, loaded relative to the page.
     * @param fontFiles font files to preload, relative to the page; empty for none.
     * @param head icon, manifest and theme colour declarations; none by default.
     * @return the page source.
     */
    fun render(
        title: String,
        scriptFileName: String,
        fontFiles: List<String> = emptyList(),
        head: WebPageHead = WebPageHead(),
    ): String =
        """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            <title>${title.escapedForHtml()}</title>${fontFiles.asPreloadLinks()}${head.asElements()}
            <style>
                html, body {
                    width: 100%;
                    height: 100%;
                    margin: 0;
                    padding: 0;
                    overflow: hidden;
                }
                #$CONTAINER_ID {
                    width: 100%;
                    height: 100%;
                }
            </style>
        </head>
        <body>
            <div id="$CONTAINER_ID"></div>
            <script src="${scriptFileName.escapedForHtml()}"></script>
        </body>
        </html>
        """.trimIndent() + "\n"

    /**
     * The preload links for a list of font files, or nothing when the list is empty.
     *
     * `as="font"` and `crossorigin` are both required for the browser to reuse the preloaded
     * response: without them it fetches the file a second time when the application asks for it,
     * which is the behaviour a preload exists to avoid.
     */
    private fun List<String>.asPreloadLinks(): String =
        joinToString("") { file ->
            val type = WebFonts.mediaType(file)?.let { " type=\"$it\"" }.orEmpty()

            "\n    <link rel=\"preload\" href=\"${file.escapedForHtml()}\" as=\"font\"$type crossorigin>"
        }

    private fun WebPageHead.asElements(): String =
        (icons.map { it.asLink() } + listOfNotNull(
            manifest?.let { """<link rel="manifest" href="${it.escapedForHtml()}">""" },
            appleTouchIcon?.let { """<link rel="apple-touch-icon" href="${it.escapedForHtml()}">""" },
            themeColor?.let { """<meta name="theme-color" content="${it.escapedForHtml()}">""" },
        )).joinToString("") { "\n    $it" }

    private fun WebIcon.asLink(): String =
        buildString {
            append("""<link rel="icon" href="${href.escapedForHtml()}"""")
            type?.let { append(""" type="${it.escapedForHtml()}"""") }
            sizes?.let { append(""" sizes="${it.escapedForHtml()}"""") }
            append(">")
        }

    /**
     * The bundle file name for a module.
     *
     * Named after the module rather than fixed, so two applications served from
     * one host do not overwrite each other's script.
     *
     * @param moduleName the Gradle module name.
     * @return the bundle file name.
     */
    fun scriptFileNameFor(moduleName: String): String = "$moduleName.js"

    /**
     * Escapes the characters that would otherwise end an attribute or element early.
     *
     * A project name is not chosen with HTML in mind, and an ampersand in one is
     * enough to produce a page that renders wrongly rather than failing.
     */
    private fun String.escapedForHtml(): String =
        replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

/**
 * One `<link rel="icon">` of the page head.
 *
 * ```kotlin
 * WebIcon.parse("favicon-32.png|32x32") // <link rel="icon" href="favicon-32.png" type="image/png" sizes="32x32">
 * ```
 *
 * @property href the icon file, relative to the page.
 * @property type the media type, or null to leave it to the browser.
 * @property sizes the `sizes` attribute, for example `32x32`, or null.
 */
data class WebIcon(val href: String, val type: String? = null, val sizes: String? = null) {

    companion object {

        /** Separates the file from its sizes in a configured icon. */
        private const val SIZES_SEPARATOR = '|'

        private val TYPES = mapOf(
            "svg" to "image/svg+xml",
            "png" to "image/png",
            "ico" to "image/x-icon",
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "webp" to "image/webp",
        )

        /**
         * Reads a configured icon: `file` or `file|sizes`. The media type follows the extension, and is
         * left out for one this does not know.
         *
         * @param spec the configured text.
         * @return the icon.
         */
        fun parse(spec: String): WebIcon {

            val href = spec.substringBefore(SIZES_SEPARATOR).trim()
            val sizes = spec.substringAfter(SIZES_SEPARATOR, "").trim().takeIf { it.isNotEmpty() }

            return WebIcon(href, TYPES[href.substringAfterLast('.', "").lowercase()], sizes)
        }
    }
}

/**
 * Optional head declarations of the page: the icons, the web manifest that makes the application
 * installable, the touch icon and the theme colour. Declared in the served HTML, they are visible
 * to the browser before the bundle runs and to crawlers and link previews, which a script that
 * appends them at run time is not.
 *
 * ```kotlin
 * WebPageHead(icons = listOf(WebIcon.parse("logo.svg")), manifest = "site.webmanifest", themeColor = "#1a1a2e")
 * ```
 *
 * @property icons the `rel="icon"` links, in order.
 * @property manifest the `rel="manifest"` href, relative to the page, or null.
 * @property appleTouchIcon the `rel="apple-touch-icon"` href, or null.
 * @property themeColor the `theme-color` meta content, or null.
 */
data class WebPageHead(
    val icons: List<WebIcon> = emptyList(),
    val manifest: String? = null,
    val appleTouchIcon: String? = null,
    val themeColor: String? = null,
)
