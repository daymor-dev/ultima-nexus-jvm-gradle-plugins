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

import java.net.URI
import java.net.URISyntaxException

/**
 * The backend address compiled into the application as `BuildConfig.BASE_URL`.
 *
 * Validated at configuration time so a mistake fails the build, not the first request on a device: only `http` and
 * `https`, a host, no credentials in the address (a URL in a build file ends up in the APK and in version control), and
 * an `http` address only to a host the network security configuration permits in cleartext, because Android would
 * refuse the connection at run time with an error that names a socket rather than the configuration.
 */
object AndroidBaseUrl {

    /** The name of the generated `BuildConfig` constant. */
    const val FIELD_NAME: String = "BASE_URL"

    /** Longest address accepted. */
    const val MAX_LENGTH: Int = 2048

    /**
     * Validates a base URL.
     *
     * @param raw the configured address.
     * @param cleartextHosts the hosts the application may reach without TLS.
     * @return the trimmed address.
     * @throws IllegalArgumentException naming the rule that was broken.
     */
    fun validate(raw: String, cleartextHosts: List<String>): String {

        val value = raw.trim()

        require(value.isNotEmpty() && value.length <= MAX_LENGTH) { invalid("must be 1-$MAX_LENGTH characters") }
        require(value.none { it.isWhitespace() || it.isISOControl() || it == '"' || it == '\\' }) {
            invalid("must not contain whitespace, quotes or backslashes")
        }

        val uri = try {
            URI(value)
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException(invalid("is not a valid URI (${e.reason})"), e)
        }
        val scheme = uri.scheme?.lowercase()

        require(scheme == "http" || scheme == "https") { invalid("must start with http:// or https://") }
        require(!uri.host.isNullOrBlank()) { invalid("has no host") }
        require(uri.userInfo == null) { invalid("must not carry credentials") }
        require(scheme == "https" || uri.host.lowercase() in cleartextHosts) {
            invalid(
                "uses http for '${uri.host}', which Android refuses unless the host is listed in " +
                    "ultimaNexusJvm.android.cleartextHosts. Use https, or list the development host there."
            )
        }
        return value
    }

    /**
     * The Java string literal for a validated address, as `buildConfigField` takes it.
     *
     * Validation rejected quotes and backslashes, so wrapping is all the escaping the value needs.
     *
     * @param validated a value returned by [validate].
     * @return the literal including its quotes.
     */
    fun literal(validated: String): String = "\"$validated\""

    private fun invalid(rule: String): String = "ultimaNexusJvm.android.baseUrl $rule."
}
