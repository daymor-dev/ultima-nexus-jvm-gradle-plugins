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

/**
 * The names a web application manifest carries.
 *
 * `name` is the full title; `short_name` is what a home screen shows under the icon, where about twelve characters fit
 * before the launcher cuts it. Nothing is truncated silently: an explicit short name is used as written (with a warning
 * above [COMFORTABLE_SHORT_NAME]), and when there is none a name that is too long for a home screen simply has no
 * `short_name`, which the manifest specification allows and the browser then falls back from.
 *
 * @property name the full name.
 * @property shortName the short name, or `null` for none.
 * @property warning a message for the build log, or `null`.
 */
data class ManifestNames(val name: String, val shortName: String?, val warning: String?) {

    companion object {

        /** Characters that fit under a home-screen icon without the launcher truncating. */
        const val COMFORTABLE_SHORT_NAME: Int = 12

        /** Longest `name` accepted. */
        const val MAX_NAME: Int = 45

        /** Longest `short_name` accepted at all. */
        const val MAX_SHORT_NAME: Int = 30

        /**
         * Validates and resolves the names.
         *
         * @param name the full name (`ultimaNexusJvm.icons.name`).
         * @param shortName the explicit short name (`ultimaNexusJvm.icons.shortName`), `null` or blank for none.
         * @return the names.
         * @throws IllegalArgumentException for an empty, overlong or control-character name.
         */
        fun of(name: String, shortName: String?): ManifestNames {

            val full = check(name, MAX_NAME, "ultimaNexusJvm.icons.name")
            val explicit = shortName?.takeIf { it.isNotBlank() }?.let { check(it, MAX_SHORT_NAME, "ultimaNexusJvm.icons.shortName") }

            if (explicit != null) {
                val warning = if (explicit.length > COMFORTABLE_SHORT_NAME) {
                    "ultimaNexusJvm.icons.shortName '$explicit' is longer than $COMFORTABLE_SHORT_NAME characters; " +
                        "a home screen will truncate it."
                } else {
                    null
                }
                return ManifestNames(full, explicit, warning)
            }
            return ManifestNames(full, full.takeIf { it.length <= COMFORTABLE_SHORT_NAME }, null)
        }

        private fun check(raw: String, max: Int, property: String): String {

            val value = raw.trim()

            require(value.isNotEmpty() && value.length <= max) { "$property must be 1-$max characters." }
            require(value.none { it.isISOControl() }) { "$property must not contain control characters." }
            return value
        }
    }
}
