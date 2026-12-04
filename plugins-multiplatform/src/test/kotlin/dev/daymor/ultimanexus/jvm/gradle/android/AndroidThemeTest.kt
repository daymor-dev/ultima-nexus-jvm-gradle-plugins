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
import javax.xml.parsers.DocumentBuilderFactory
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class AndroidThemeTest {

    @Test
    fun `no theme means the default no-action-bar device theme`() {
        assertThat(AndroidTheme.parent(null)).isEqualTo("DeviceDefault.NoActionBar")
        assertThat(AndroidTheme.parent("  ")).isEqualTo(AndroidTheme.DEFAULT_PARENT)
    }

    @Test
    fun `a framework style is accepted with or without the Theme prefix`() {
        assertThat(AndroidTheme.parent("Material.Light.NoActionBar")).isEqualTo("Material.Light.NoActionBar")
        assertThat(AndroidTheme.parent(" Theme.Material.Light.NoActionBar ")).isEqualTo("Material.Light.NoActionBar")
    }

    @ParameterizedTest
    @ValueSource(strings = ["@android:style/Theme.Material", "Material..Light", ".Material", "Mat erial", "Material\"/>", "Theme.AppCompat:x", "1Material"])
    fun `anything that is not dot-separated letters and digits is refused`(raw: String) {
        assertThatThrownBy { AndroidTheme.parent(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.android.theme")
    }

    @Test
    fun `without a window background the manifest points straight at the framework style`() {
        assertThat(AndroidTheme.reference("Material.Light.NoActionBar", null))
            .isEqualTo("@android:style/Theme.Material.Light.NoActionBar")
    }

    @Test
    fun `with a window background the manifest points at the generated style that inherits the parent`() {
        val colour = HexColor.parse("#2B1B7E", "p")

        assertThat(AndroidTheme.reference("Material.Light.NoActionBar", colour)).isEqualTo("@style/Theme.UltimaNexus")

        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(AndroidTheme.render("Material.Light.NoActionBar", colour).byteInputStream())
        val style = document.getElementsByTagName("style").item(0)
        val item = document.getElementsByTagName("item").item(0)

        assertThat(style.attributes.getNamedItem("name").nodeValue).isEqualTo("Theme.UltimaNexus")
        assertThat(style.attributes.getNamedItem("parent").nodeValue).isEqualTo("@android:style/Theme.Material.Light.NoActionBar")
        assertThat(item.attributes.getNamedItem("name").nodeValue).isEqualTo("android:windowBackground")
        assertThat(item.textContent).isEqualTo("#2B1B7E")
    }

    @Test
    fun `the manifest carries the configured theme and defaults to the one without a DayNight requirement`() {
        val custom = AndroidApplicationManifest.render(
            "L",
            AndroidApplicationManifest.Options(theme = AndroidTheme.reference("Material.Light.NoActionBar", null)),
        )

        assertThat(custom).contains("android:theme=\"@android:style/Theme.Material.Light.NoActionBar\"")
        assertThat(AndroidApplicationManifest.render("L")).contains("android:theme=\"@android:style/Theme.DeviceDefault.NoActionBar\"")
    }
}
