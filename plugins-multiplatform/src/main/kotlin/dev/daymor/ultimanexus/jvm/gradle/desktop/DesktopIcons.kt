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

/**
 * The per-platform icon files of a packaged desktop application.
 *
 * jpackage takes one icon per platform in that platform's format (`png` on Linux, `icns` on macOS,
 * `ico` on Windows), and without one the installer carries the JDK's default icon. Each platform
 * is configured on its own, or all at once from a directory holding `icon.png`, `icon.icns` and
 * `icon.ico`; a platform property wins over the directory, and a platform with no file keeps the
 * default.
 *
 * ```kotlin
 * val icons = DesktopIcons.resolve(projectDir) { key -> properties[key] }
 * ```
 *
 * @property linux the Linux icon, or null.
 * @property macos the macOS icon, or null.
 * @property windows the Windows icon, or null.
 */
data class DesktopIcons(val linux: File?, val macos: File?, val windows: File?) {

    companion object {

        /** Property naming the Linux icon, relative to the project directory. */
        const val LINUX_KEY: String = "ultimaNexusJvm.desktop.icon.linux"

        /** Property naming the macOS icon, relative to the project directory. */
        const val MACOS_KEY: String = "ultimaNexusJvm.desktop.icon.macos"

        /** Property naming the Windows icon, relative to the project directory. */
        const val WINDOWS_KEY: String = "ultimaNexusJvm.desktop.icon.windows"

        /** Property naming a directory with `icon.png`, `icon.icns` and `icon.ico`. */
        const val DIRECTORY_KEY: String = "ultimaNexusJvm.desktop.icon.directory"

        /**
         * Resolves the icons.
         *
         * @param projectDir the directory relative paths are resolved against.
         * @param property looks up a property by key, null when unset or blank.
         * @return the resolved icons.
         * @throws IllegalArgumentException when a named file does not exist.
         */
        fun resolve(projectDir: File, property: (String) -> String?): DesktopIcons {

            val directory = property(DIRECTORY_KEY)?.takeIf { it.isNotBlank() }?.let { projectDir.resolve(it) }

            fun pick(key: String, fileName: String): File? {
                val named = property(key)?.takeIf { it.isNotBlank() }

                if (named != null) {
                    val file = projectDir.resolve(named)
                    require(file.isFile) { "$key names '$named', which is not a file under $projectDir." }
                    return file
                }

                return directory?.resolve(fileName)?.takeIf { it.isFile }
            }

            return DesktopIcons(
                linux = pick(LINUX_KEY, "icon.png"),
                macos = pick(MACOS_KEY, "icon.icns"),
                windows = pick(WINDOWS_KEY, "icon.ico"),
            )
        }
    }
}
