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

package dev.daymor.ultimanexus.jvm.gradle.desktop

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class DesktopDistributionFormatsTest {

    private companion object {

        const val WINDOWS = "Windows 11"
        const val MAC = "Mac OS X"
        const val LINUX = "Linux"
    }

    @Test
    fun `currentOs resolves to the host's own formats so a build never asks jpackage to cross-compile`() {
        assertThat(DesktopDistributionFormats.resolve("currentOs", WINDOWS)).containsExactly("Msi", "Exe")
        assertThat(DesktopDistributionFormats.resolve("currentOs", MAC)).containsExactly("Dmg", "Pkg")
        assertThat(DesktopDistributionFormats.resolve("currentOs", LINUX)).containsExactly("Deb", "Rpm")
    }

    @Test
    fun `currentOs is matched case-insensitively so a property value is not silently read as a format`() {
        assertThat(DesktopDistributionFormats.resolve("CurrentOS", LINUX)).containsExactly("Deb", "Rpm")
    }

    @Test
    fun `an explicit list is honoured so a build can ask for one format of several the host supports`() {
        assertThat(DesktopDistributionFormats.resolve("Deb", LINUX)).containsExactly("Deb")
    }

    @Test
    fun `whitespace and empty entries are tolerated because a property list is hand-written`() {
        assertThat(DesktopDistributionFormats.resolve(" Deb , , Rpm ", LINUX)).containsExactly("Deb", "Rpm")
    }

    @Test
    fun `an unrecognised host yields no formats rather than a wrong guess`() {
        assertThat(DesktopDistributionFormats.forHost("Plan 9")).isEmpty()
    }

    @Test
    fun `a format the host cannot build is reported as such, which is what lets configuration refuse it`() {
        assertThat(DesktopDistributionFormats.isBuildableOn("Dmg", LINUX))
            .`as`("jpackage cannot build a macOS installer on Linux")
            .isFalse()
        assertThat(DesktopDistributionFormats.isBuildableOn("Deb", LINUX)).isTrue()
    }

    @Test
    fun `format matching ignores case so a lower-cased property value still resolves`() {
        assertThat(DesktopDistributionFormats.isBuildableOn("deb", LINUX)).isTrue()
    }

    @Test
    fun `darwin is recognised as macOS because some JVMs report it that way`() {
        assertThat(DesktopDistributionFormats.forHost("Darwin")).containsExactly("Dmg", "Pkg")
    }
}
