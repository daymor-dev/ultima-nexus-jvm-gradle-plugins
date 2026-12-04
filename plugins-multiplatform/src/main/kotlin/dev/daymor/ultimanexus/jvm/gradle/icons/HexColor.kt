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

/** A colour written as `#RRGGBB`, the one form every target (Android resources, web manifest, canvas fill) accepts. */
data class HexColor(val red: Int, val green: Int, val blue: Int) {

    /** The `#RRGGBB` text, upper case. */
    val text: String get() = "#%02X%02X%02X".format(red, green, blue)

    /** The `0xRRGGBB` value for `java.awt.Color(int)`. */
    val rgb: Int get() = (red shl 16) or (green shl 8) or blue

    companion object {

        private val PATTERN = Regex("#([0-9A-Fa-f]{2})([0-9A-Fa-f]{2})([0-9A-Fa-f]{2})")

        /**
         * Parses `#RRGGBB`.
         *
         * @param raw the configured text.
         * @param property the property it came from, for the message.
         * @return the colour.
         * @throws IllegalArgumentException when it is not exactly six hex digits after a hash.
         */
        fun parse(raw: String, property: String): HexColor {

            val match = PATTERN.matchEntire(raw.trim())
                ?: throw IllegalArgumentException("$property '$raw' must be a colour written #RRGGBB.")
            val (red, green, blue) = match.destructured.toList().map { it.toInt(HEX_RADIX) }

            return HexColor(red, green, blue)
        }

        private const val HEX_RADIX = 16
    }
}
