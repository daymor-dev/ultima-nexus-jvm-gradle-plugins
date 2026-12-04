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

/**
 * Resolves which installer formats a desktop build should produce.
 *
 * jpackage, which does the packaging, **cannot cross-compile**: a `dmg` is
 * buildable only on macOS and an `msi` only on Windows. So the useful default is
 * not a list of formats but "whatever this machine can build", and naming a
 * format the host cannot produce should be a clear message rather than a
 * jpackage failure three minutes in.
 *
 * ```kotlin
 * val formats = DesktopDistributionFormats.resolve("currentOs", "Linux")
 * // -> [Deb]
 * ```
 */
object DesktopDistributionFormats {

    /** The value asking for the formats the current operating system supports. */
    const val CURRENT_OS: String = "currentOs"

    /** Separates formats in the configured list. */
    private const val SEPARATOR = ","

    private val WINDOWS_FORMATS = listOf("Msi", "Exe")

    private val MAC_FORMATS = listOf("Dmg", "Pkg")

    private val LINUX_FORMATS = listOf("Deb", "Rpm")

    /**
     * The formats to build, as Compose `TargetFormat` names.
     *
     * @param configured the configured value, or `currentOs`.
     * @param osName the operating system name, as `System.getProperty("os.name")` reports it.
     * @return the format names, in a fixed order, empty when the host has none.
     */
    fun resolve(configured: String, osName: String): List<String> {

        if (configured.trim().equals(CURRENT_OS, ignoreCase = true)) {
            return forHost(osName)
        }

        return configured.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * The formats the host operating system can build.
     *
     * Only the first of each pair would be produced by a bare
     * `packageDistributionForCurrentOS`; both are returned so a build can ask
     * for either without naming a platform.
     *
     * @param osName the operating system name.
     * @return the buildable format names, empty for an unrecognised host.
     */
    fun forHost(osName: String): List<String> {

        val normalized = osName.lowercase()

        return when {
            normalized.contains("mac") || normalized.contains("darwin") -> MAC_FORMATS
            normalized.contains("win") -> WINDOWS_FORMATS
            normalized.contains("nux") || normalized.contains("nix") -> LINUX_FORMATS
            else -> emptyList()
        }
    }

    /**
     * Whether the host can build the named format.
     *
     * @param format a Compose `TargetFormat` name.
     * @param osName the operating system name.
     * @return whether this machine can produce it.
     */
    fun isBuildableOn(format: String, osName: String): Boolean =
        forHost(osName).any { it.equals(format, ignoreCase = true) }
}
