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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class WebFontsTest {

    @Test
    fun `no value means no font, so a Latin-only application pays for no fetch`() {
        assertThat(WebFonts.parse(null)).isEmpty()
        assertThat(WebFonts.parse(" , ")).isEmpty()
    }

    @Test
    fun `relative font files are accepted and de-duplicated in order`() {
        assertThat(WebFonts.parse(" fonts/NotoSansJP-subset.ttf, Latin.woff2 ,fonts/NotoSansJP-subset.ttf"))
            .containsExactly("fonts/NotoSansJP-subset.ttf", "Latin.woff2")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "/etc/fonts/a.ttf", "https://cdn.example.com/a.ttf", "//cdn.example.com/a.ttf", "../a.ttf", "fonts/../a.ttf",
            "a b.ttf", "fonts/a.ttf\"onload=", "fonts/", "fonts/readme.txt", "fonts/noextension",
        ]
    )
    fun `a path that escapes the page, names a host or is not a font is refused`(raw: String) {
        assertThatThrownBy { WebFonts.parse(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.web.fonts")
    }

    @Test
    fun `the preload hint declares the media type so a browser skips a format it cannot decode`() {
        assertThat(WebFonts.mediaType("a/B.TTF")).isEqualTo("font/ttf")
        assertThat(WebFonts.mediaType("a.otf")).isEqualTo("font/otf")
        assertThat(WebFonts.mediaType("a.woff")).isEqualTo("font/woff")
        assertThat(WebFonts.mediaType("a.woff2")).isEqualTo("font/woff2")
        assertThat(WebFonts.mediaType("a.png")).isNull()
        assertThat(WebApplicationPage.render("T", "t.js", listOf("fonts/a.woff2"))).contains("type=\"font/woff2\" crossorigin")
    }
}
