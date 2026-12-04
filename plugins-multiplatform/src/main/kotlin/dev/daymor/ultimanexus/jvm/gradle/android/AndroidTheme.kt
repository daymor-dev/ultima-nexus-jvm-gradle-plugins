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

package dev.daymor.ultimanexus.jvm.gradle.android

import dev.daymor.ultimanexus.jvm.gradle.icons.HexColor

/**
 * The window theme of the generated manifest.
 *
 * The window theme decides what the user sees between tapping the icon and the first Compose frame, so its background
 * has to match the application: a dark app on a white cold-start window flashes. The theme is a framework style
 * (`android:Theme.<name>`), never an AppCompat or Material-components one, because those come from libraries a Compose
 * application does not necessarily depend on.
 */
object AndroidTheme {

    /** The parent used when none is configured; it exists since API 14, below the plugin's default `minSdk`. */
    const val DEFAULT_PARENT: String = "DeviceDefault.NoActionBar"

    /** The style the generated resource declares when a window background is configured. */
    const val STYLE_NAME: String = "Theme.UltimaNexus"

    /** The path of the generated resource under a resource directory. */
    const val RESOURCE_PATH: String = "values/ultima_nexus_theme.xml"

    private val PARENT = Regex("[A-Za-z][A-Za-z0-9]*(\\.[A-Za-z][A-Za-z0-9]*)*")

    /**
     * Validates a framework parent style.
     *
     * @param raw `Material.Light.NoActionBar`, optionally written `Theme.Material.Light.NoActionBar`.
     * @return the name without the `Theme.` prefix.
     * @throws IllegalArgumentException unless it is dot-separated letters and digits.
     */
    fun parent(raw: String?): String {

        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_PARENT
        val name = value.removePrefix("Theme.")

        require(PARENT.matches(name)) {
            "ultimaNexusJvm.android.theme '$value' must be a framework style such as Material.Light.NoActionBar " +
                "(dot-separated letters and digits). For an AppCompat or Material-components theme write src/main/AndroidManifest.xml."
        }
        return name
    }

    /**
     * The manifest reference for the theme.
     *
     * @param parent a name returned by [parent].
     * @param windowBackground the configured window background, `null` for none.
     * @return `@android:style/Theme.<parent>`, or `@style/Theme.UltimaNexus` when a generated style is needed.
     */
    fun reference(parent: String, windowBackground: HexColor?): String =
        if (windowBackground == null) "@android:style/Theme.$parent" else "@style/$STYLE_NAME"

    /**
     * The generated style: the framework parent plus the window background.
     *
     * @param parent a name returned by [parent].
     * @param windowBackground the validated colour.
     * @return the resource XML.
     */
    fun render(parent: String, windowBackground: HexColor): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<!-- Generated from ultimaNexusJvm.android.theme and windowBackground. -->")
        appendLine("<resources>")
        appendLine("""    <style name="$STYLE_NAME" parent="@android:style/Theme.$parent">""")
        appendLine("""        <item name="android:windowBackground">${windowBackground.text}</item>""")
        appendLine("    </style>")
        appendLine("</resources>")
    }
}
