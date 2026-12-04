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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SvgPreflightTest {

    private companion object {

        const val OK = """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 10 10">
            <defs><linearGradient id="g"><stop offset="0" stop-color="#fff"/></linearGradient></defs>
            <rect width="10" height="10" fill="url(#g)"/><use xlink:href="#g"/>
            <image href="data:image/png;base64,AAAA" width="1" height="1"/></svg>"""
    }

    @Test
    fun `an ordinary svg with local references and inline data passes`() {
        SvgPreflight.check(OK.toByteArray(), "p")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "<!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"http://x/y.dtd\"><svg/>",
            "<!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><svg/>",
            "<svg><script>alert(1)</script></svg>",
            "<svg><foreignObject><div/></foreignObject></svg>",
            "<svg onload=\"alert(1)\"/>",
            "<svg><image xlink:href=\"http://evil.example/x.png\"/></svg>",
            "<svg><image href='file:///etc/passwd'/></svg>",
            "<svg><rect fill=\"url(http://evil.example/g.svg#a)\"/></svg>",
            "<svg><style>@import url(http://evil.example/a.css);</style></svg>",
        ]
    )
    fun `scripts, entities and external references are refused with the property named`(svg: String) {
        assertThatThrownBy { SvgPreflight.check(svg.toByteArray(), "ultimaNexusJvm.icons.source") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.icons.source")
    }

    @Test
    fun `an empty, oversized or non-svg file is refused`() {
        assertThatThrownBy { SvgPreflight.check(ByteArray(0), "p") }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { SvgPreflight.check(ByteArray(SvgPreflight.MAX_BYTES + 1), "p") }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { SvgPreflight.check("<html></html>".toByteArray(), "p") }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
