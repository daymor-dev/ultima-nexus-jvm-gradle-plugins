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

class HexColorTest {

    @Test
    fun `a six digit colour parses in either case and prints in upper case`() {
        val colour = HexColor.parse(" #2b1B7e ", "p")

        assertThat(colour).isEqualTo(HexColor(0x2B, 0x1B, 0x7E))
        assertThat(colour.text).isEqualTo("#2B1B7E")
        assertThat(colour.rgb).isEqualTo(0x2B1B7E)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "2B1B7E", "#FFF", "#GGGGGG", "#12345678", "red", "#2B1B7E; x", "rgb(1,2,3)"])
    fun `anything but hash and six hex digits is refused with the property named`(raw: String) {
        assertThatThrownBy { HexColor.parse(raw, "ultimaNexusJvm.icons.backgroundColor") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.icons.backgroundColor")
    }
}
