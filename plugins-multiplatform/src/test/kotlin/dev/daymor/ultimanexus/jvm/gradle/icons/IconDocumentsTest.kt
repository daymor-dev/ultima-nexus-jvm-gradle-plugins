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

import javax.xml.parsers.DocumentBuilderFactory
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class IconDocumentsTest {

    private fun parse(xml: String) =
        DocumentBuilderFactory.newInstance().also { it.isNamespaceAware = true }.newDocumentBuilder().parse(xml.byteInputStream())

    @Test
    fun `the adaptive icon is well formed and layers background, foreground and optionally the themed layer`() {
        val plain = parse(IconDocuments.androidAdaptiveIcon(monochrome = false))
        val themed = parse(IconDocuments.androidAdaptiveIcon(monochrome = true))

        assertThat(plain.documentElement.tagName).isEqualTo("adaptive-icon")
        assertThat(plain.getElementsByTagName("background").length).isEqualTo(1)
        assertThat(plain.getElementsByTagName("foreground").length).isEqualTo(1)
        assertThat(plain.getElementsByTagName("monochrome").length).isZero()
        assertThat(themed.getElementsByTagName("monochrome").length).isEqualTo(1)
        assertThat(IconDocuments.androidAdaptiveIcon(false)).contains("@color/${IconDocuments.ANDROID_BACKGROUND_RESOURCE}")
    }

    @Test
    fun `the background colour resource carries the validated colour`() {
        val document = parse(IconDocuments.androidBackground(HexColor.parse("#2b1b7e", "p")))

        assertThat(document.getElementsByTagName("color").item(0).textContent).isEqualTo("#2B1B7E")
        assertThat(document.getElementsByTagName("color").item(0).attributes.getNamedItem("name").nodeValue)
            .isEqualTo(IconDocuments.ANDROID_BACKGROUND_RESOURCE)
    }

    @Test
    fun `the web manifest names the files the plan writes`() {
        val json = IconDocuments.webManifest(ManifestNames.of("Sample Application", "SA"), HexColor.parse("#2B1B7E", "p"), HexColor.parse("#FFFFFF", "p"))
        val files = IconPlan.of(IconPlatform.WEB, false).pngs.map { it.path } + "favicon.svg"

        assertThat(json).contains("\"name\": \"Sample Application\"", "\"short_name\": \"SA\"")
            .contains("\"theme_color\": \"#2B1B7E\"", "\"background_color\": \"#FFFFFF\"")
            .contains("\"purpose\": \"maskable\"")
        Regex("\"src\": \"([^\"]+)\"").findAll(json).map { it.groupValues[1] }.forEach { src ->
            assertThat(files).contains(src)
        }
    }

    @Test
    fun `a name with quotes, backslashes or control characters cannot break the manifest`() {
        val json = IconDocuments.webManifest(ManifestNames.of("A\"B\\C", "D"), HexColor(0, 0, 0), HexColor(255, 255, 255))

        assertThat(json).contains("\"name\": \"A\\\"B\\\\C\"")
        assertThat(json.lines().count { it.contains("\"name\"") }).isEqualTo(1)
    }

    @Test
    fun `a generated background image replaces the colour layer and the colour file is not referenced`() {
        val image = parse(IconDocuments.androidAdaptiveIcon(monochrome = false, backgroundImage = true))
        val drawable = image.getElementsByTagName("background").item(0).attributes
            .getNamedItemNS("http://schemas.android.com/apk/res/android", "drawable").nodeValue

        assertThat(drawable).isEqualTo("@mipmap/ic_launcher_background")
    }

    @Test
    fun `the manifest references the launcher icon resources the plan writes`() {
        assertThat(IconDocuments.ANDROID_ICON_REFERENCE).isEqualTo("@mipmap/ic_launcher")
        assertThat(IconDocuments.ANDROID_ROUND_ICON_REFERENCE).isEqualTo("@mipmap/ic_launcher_round")
        assertThat(IconPlan.of(IconPlatform.ANDROID, false).pngs.map { it.path })
            .contains("mipmap-mdpi/ic_launcher.png", "mipmap-mdpi/ic_launcher_round.png")
    }
}
