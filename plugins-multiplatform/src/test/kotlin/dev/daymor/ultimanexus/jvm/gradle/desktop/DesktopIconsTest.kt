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

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopIconsTest {

    @TempDir
    lateinit var projectDir: File

    private fun file(name: String): File = projectDir.resolve(name).apply { parentFile.mkdirs(); writeText("x") }

    @Test
    fun `no icon property means no icon, so the JDK default stays for an application that names none`() {
        val icons = DesktopIcons.resolve(projectDir) { null }

        assertThat(icons.linux).isNull()
        assertThat(icons.macos).isNull()
        assertThat(icons.windows).isNull()
    }

    @Test
    fun `each platform property resolves to a file relative to the project directory`() {
        val linux = file("icons/app.png")
        val macos = file("icons/app.icns")
        val windows = file("icons/app.ico")
        val values = mapOf(
            DesktopIcons.LINUX_KEY to "icons/app.png",
            DesktopIcons.MACOS_KEY to "icons/app.icns",
            DesktopIcons.WINDOWS_KEY to "icons/app.ico",
        )

        val icons = DesktopIcons.resolve(projectDir) { values[it] }

        assertThat(icons.linux).isEqualTo(linux)
        assertThat(icons.macos).isEqualTo(macos)
        assertThat(icons.windows).isEqualTo(windows)
    }

    @Test
    fun `an icon directory supplies icon dot png, icns and ico for the platforms that have one`() {
        file("icons/icon.png")
        file("icons/icon.ico")
        val values = mapOf(DesktopIcons.DIRECTORY_KEY to "icons")

        val icons = DesktopIcons.resolve(projectDir) { values[it] }

        assertThat(icons.linux).isEqualTo(projectDir.resolve("icons/icon.png"))
        assertThat(icons.windows).isEqualTo(projectDir.resolve("icons/icon.ico"))
        assertThat(icons.macos).isNull()
    }

    @Test
    fun `a platform property wins over the directory`() {
        file("icons/icon.png")
        val own = file("own.png")
        val values = mapOf(DesktopIcons.DIRECTORY_KEY to "icons", DesktopIcons.LINUX_KEY to "own.png")

        val icons = DesktopIcons.resolve(projectDir) { values[it] }

        assertThat(icons.linux).isEqualTo(own)
    }

    @Test
    fun `a named icon that does not exist fails with the property and the path`() {
        val values = mapOf(DesktopIcons.WINDOWS_KEY to "missing.ico")

        assertThatThrownBy { DesktopIcons.resolve(projectDir) { values[it] } }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining(DesktopIcons.WINDOWS_KEY)
            .hasMessageContaining("missing.ico")
    }
}
