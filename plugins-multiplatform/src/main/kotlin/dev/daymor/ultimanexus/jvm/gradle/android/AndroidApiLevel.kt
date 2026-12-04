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

import org.gradle.api.InvalidUserDataException

/**
 * An Android platform level written the way the SDK names it: a major API level and, since Android 16, a minor one.
 *
 * "37" is API level 37 and "37.1" its first minor release (the SDK platform `android-37.1`). A library can require the
 * minor release, and Gradle then refuses to compile against `37` with "requires libraries and applications that depend
 * on it to compile against version 37.1 or later of the Android APIs", so a build must be able to say it.
 *
 * Kept free of Android Gradle plugin types, so reading a property never loads that plugin; [AndroidCompileSdk]
 * applies it.
 *
 * ```kotlin
 * val level = AndroidApiLevel.parse("37.1", "ultimaNexusJvm.android.compileSdk")
 * ```
 *
 * @property major the major API level.
 * @property minor the minor API level, 0 for the base release.
 */
data class AndroidApiLevel(val major: Int, val minor: Int = 0) {

    init {
        require(major > 0) { "The major API level must be positive, was $major" }
        require(minor >= 0) { "The minor API level must not be negative, was $minor" }
    }

    /** The level as the SDK writes it: "37" for the base release, "37.1" for a minor one. */
    override fun toString(): String = if (minor == 0) "$major" else "$major.$minor"

    companion object {

        private val FORMAT = Regex("""(\d{1,3})(?:\.(\d{1,2}))?""")

        /**
         * Reads a level from a property value.
         *
         * @param text the value, "37" or "37.1"; surrounding whitespace is ignored.
         * @param property the property the value came from, named in the message when it is not a level.
         * @return the level.
         * @throws InvalidUserDataException when the value is not a major level with an optional minor one.
         */
        fun parse(text: String, property: String): AndroidApiLevel {

            val match = FORMAT.matchEntire(text.trim())
                ?: throw InvalidUserDataException(
                    "'$property' is '$text', which is not an Android API level: write the major level (37) " +
                        "or the major level with its minor release (37.1)."
                )
            val major = match.groupValues[1].toInt()

            if (major == 0) {
                throw InvalidUserDataException("'$property' is '$text': the major API level must be positive.")
            }
            return AndroidApiLevel(major, match.groupValues[2].ifEmpty { "0" }.toInt())
        }
    }
}
