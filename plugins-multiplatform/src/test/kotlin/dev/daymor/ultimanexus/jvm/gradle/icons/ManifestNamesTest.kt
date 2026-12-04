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

class ManifestNamesTest {

    @Test
    fun `an explicit short name is used exactly as written`() {
        assertThat(ManifestNames.of("Sample Application", "SA")).isEqualTo(ManifestNames("Sample Application", "SA", null))
    }

    @Test
    fun `a short name above twelve characters is kept and warned about, never truncated`() {
        val names = ManifestNames.of("Sample Application", "Sample Short Name")

        assertThat(names.shortName).isEqualTo("Sample Short Name")
        assertThat(names.warning).contains("ultimaNexusJvm.icons.shortName").contains("truncate")
    }

    @Test
    fun `without a short name a name that fits a home screen is its own short name`() {
        assertThat(ManifestNames.of("Tickets", null).shortName).isEqualTo("Tickets")
        assertThat(ManifestNames.of("Tickets", "  ").shortName).isEqualTo("Tickets")
    }

    @Test
    fun `without a short name a name that does not fit has none rather than a cut one`() {
        val names = ManifestNames.of("Sample Application", null)

        assertThat(names.shortName).isNull()
        assertThat(names.warning).isNull()
    }

    @Test
    fun `empty, overlong and control-character names are refused with the property named`() {
        assertThatThrownBy { ManifestNames.of(" ", null) }.hasMessageContaining("ultimaNexusJvm.icons.name")
        assertThatThrownBy { ManifestNames.of("a".repeat(ManifestNames.MAX_NAME + 1), null) }.hasMessageContaining("icons.name")
        assertThatThrownBy { ManifestNames.of("a\nb", null) }.hasMessageContaining("control")
        assertThatThrownBy { ManifestNames.of("ok", "a".repeat(ManifestNames.MAX_SHORT_NAME + 1)) }
            .hasMessageContaining("ultimaNexusJvm.icons.shortName")
        assertThatThrownBy { ManifestNames.of("ok", "a\tb") }.hasMessageContaining("shortName")
    }
}
