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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class AndroidShellTest {

    @Test
    fun `a gated shell registers its Application, named after the shell`() {
        assertThat(AndroidShell.applicationClass(null, "Tickets", gated = true)).isEqualTo(".TicketsApplication")
    }

    @Test
    fun `an ungated shell scaffolds no Application, so none is registered`() {
        assertThat(AndroidShell.applicationClass(null, "Tickets", gated = false)).isNull()
        assertThat(AndroidShell.applicationClass(null, null, gated = true)).isNull()
        assertThat(AndroidShell.applicationClass("  ", "  ", gated = true)).isNull()
    }

    @Test
    fun `an explicit class wins over the shell`() {

        assertThat(AndroidShell.applicationClass(".MyApp", "Tickets", gated = true)).isEqualTo(".MyApp")
        assertThat(AndroidShell.applicationClass("com.example.MyApp", null, gated = false)).isEqualTo("com.example.MyApp")
    }

    @Test
    fun `names that are not Kotlin type names are refused before they reach a manifest`() {
        assertThatThrownBy { AndroidShell.applicationClass(null, "tickets", gated = true) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.android.shell")
        assertThatThrownBy { AndroidShell.applicationClass(null, "A".repeat(41), gated = true) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { AndroidShell.applicationClass("Bad\"Name", null, gated = false) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("applicationClass")
        assertThatThrownBy { AndroidShell.className(".a b", "p") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the class names match the ones the framework shell scaffolds`() {

        assertThat(AndroidShell.MAIN_ACTIVITY).isEqualTo(AndroidApplicationManifest.ACTIVITY_CLASS_NAME)
        assertThat(AndroidShell.REDIRECT_ACTIVITY).isEqualTo(".AuthRedirectActivity")
    }
}
