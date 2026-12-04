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
 * The text files that accompany the rasters: Android adaptive-icon resources and the web manifest.
 *
 * Pure string builders with validated inputs, so the XML and JSON a stranger's build writes are tested without a build.
 */
object IconDocuments {

    /** The Android colour resource the adaptive icons use as their background layer. */
    const val ANDROID_BACKGROUND_RESOURCE: String = "ic_launcher_background"

    /** The manifest references to the generated launcher icons. */
    const val ANDROID_ICON_REFERENCE: String = "@mipmap/ic_launcher"

    /** The manifest reference to the round variant. */
    const val ANDROID_ROUND_ICON_REFERENCE: String = "@mipmap/ic_launcher_round"

    /**
     * An adaptive icon (API 26 and later).
     *
     * @param monochrome whether to add the themed layer.
     * @param backgroundImage whether the background is a generated image (a gradient, say) instead of the colour.
     * @return the XML for `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` (they share the content: the
     *   launcher applies its own mask).
     */
    fun androidAdaptiveIcon(monochrome: Boolean, backgroundImage: Boolean = false): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<!-- Generated from ultimaNexusJvm.icons.source. -->")
        appendLine("""<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">""")
        val background = if (backgroundImage) "@mipmap/ic_launcher_background" else "@color/$ANDROID_BACKGROUND_RESOURCE"

        appendLine("""    <background android:drawable="$background" />""")
        appendLine("""    <foreground android:drawable="@mipmap/ic_launcher_foreground" />""")
        if (monochrome) {
            appendLine("""    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />""")
        }
        appendLine("</adaptive-icon>")
    }

    /**
     * The background colour resource.
     *
     * @param color the validated colour.
     * @return the XML for `values/ic_launcher_background.xml`.
     */
    fun androidBackground(color: HexColor): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<resources>")
        appendLine("""    <color name="$ANDROID_BACKGROUND_RESOURCE">${color.text}</color>""")
        appendLine("</resources>")
    }

    /**
     * The web application manifest that makes the page installable.
     *
     * @param names the validated application names.
     * @param themeColor the browser chrome colour.
     * @param backgroundColor the splash background.
     * @return the JSON for `manifest.webmanifest`.
     */
    fun webManifest(names: ManifestNames, themeColor: HexColor, backgroundColor: HexColor): String = buildString {
        appendLine("{")
        appendLine("""  "name": ${json(names.name)},""")
        names.shortName?.let { appendLine("""  "short_name": ${json(it)},""") }
        appendLine("""  "start_url": ".",""")
        appendLine("""  "display": "standalone",""")
        appendLine("""  "background_color": "${backgroundColor.text}",""")
        appendLine("""  "theme_color": "${themeColor.text}",""")
        appendLine("""  "icons": [""")
        appendLine("""    { "src": "icon-192.png", "sizes": "192x192", "type": "image/png", "purpose": "any" },""")
        appendLine("""    { "src": "icon-512.png", "sizes": "512x512", "type": "image/png", "purpose": "any" },""")
        appendLine("""    { "src": "icon-maskable-512.png", "sizes": "512x512", "type": "image/png", "purpose": "maskable" },""")
        appendLine("""    { "src": "favicon.svg", "sizes": "any", "type": "image/svg+xml" }""")
        appendLine("  ]")
        appendLine("}")
    }

    private fun json(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when {
                ch == '"' -> append("\\\"")
                ch == '\\' -> append("\\\\")
                ch.code < CONTROL_LIMIT -> append("\\u%04x".format(ch.code))
                else -> append(ch)
            }
        }
        append('"')
    }

    private const val CONTROL_LIMIT = 0x20
}
