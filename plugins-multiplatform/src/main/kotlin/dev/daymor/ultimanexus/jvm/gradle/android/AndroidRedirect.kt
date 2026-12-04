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

/**
 * The address a provider sign-in sends the browser back to, as the Android manifest has to declare it.
 *
 * It is the one place an application accepts input from outside the process, so it is validated before it reaches a
 * manifest: either a claimed `https` link (preferred where the platform can verify it) or a private-use scheme in
 * reverse-domain form with a plain path, as RFC 8252 section 7 prescribes. The rules mirror what the framework's
 * application shell checks (`RedirectUri`), so a value one accepts the other accepts.
 *
 * @property scheme the URI scheme, lower case.
 * @property host the host of an `https` link, `null` for a private-use scheme.
 * @property path the path, starting with a slash.
 */
data class AndroidRedirect(val scheme: String, val host: String?, val path: String) {

    /** A claimed `https` link is verified against the site's `assetlinks.json`; a private scheme cannot be. */
    val verifiable: Boolean get() = scheme == HTTPS

    companion object {

        /** The manifest placeholder carrying the scheme, for a hand-written manifest to reference. */
        const val SCHEME_PLACEHOLDER: String = "ultimaNexusRedirectScheme"

        /** The manifest placeholder carrying the host, empty for a private-use scheme. */
        const val HOST_PLACEHOLDER: String = "ultimaNexusRedirectHost"

        /** The manifest placeholder carrying the path. */
        const val PATH_PLACEHOLDER: String = "ultimaNexusRedirectPath"

        /** Longest redirect accepted; far above any real one and far below anything that could hurt. */
        const val MAX_LENGTH: Int = 512

        private const val HTTPS = "https"

        private val REVERSE_DOMAIN_SCHEME = Regex("[a-z][a-z0-9]*(\\.[a-z0-9][a-z0-9-]*)+")

        private val HOST = Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+")

        private val PATH = Regex("/[A-Za-z0-9._~/-]*")

        /**
         * Parses and validates a redirect URI.
         *
         * @param raw `com.example.app:/oauth2redirect` or `https://app.example.com/oauth2redirect`.
         * @return the validated redirect.
         * @throws IllegalArgumentException naming the property and the rule that was broken.
         */
        fun parse(raw: String): AndroidRedirect {

            val value = raw.trim()

            require(value.isNotEmpty() && value.length <= MAX_LENGTH) { invalid(value, "must be 1-$MAX_LENGTH characters") }
            require(value.none { it.isWhitespace() || it.isISOControl() }) { invalid(value, "must not contain whitespace") }
            require(!value.contains('?') && !value.contains('#')) { invalid(value, "must not carry a query or a fragment") }
            require(!value.contains('@')) { invalid(value, "must not carry user information") }

            val scheme = value.substringBefore(':', "").lowercase()
            val rest = value.substringAfter(':', "")

            require(scheme.isNotEmpty() && rest.startsWith("/")) { invalid(value, "must be '<scheme>:/<path>' or 'https://<host>/<path>'") }

            return if (scheme == HTTPS) {
                require(rest.startsWith("//")) { invalid(value, "an https redirect needs '//<host>/<path>'") }
                val hostAndPath = rest.removePrefix("//")
                val host = hostAndPath.substringBefore('/').lowercase()
                val path = "/" + hostAndPath.substringAfter('/', "")

                require(HOST.matches(host)) { invalid(value, "has no valid host name (ports are not supported)") }
                create(scheme, host, path, value)
            } else {
                require(REVERSE_DOMAIN_SCHEME.matches(scheme)) {
                    invalid(value, "a private-use scheme must be in reverse-domain form such as 'com.example.app'")
                }
                require(!rest.startsWith("//")) { invalid(value, "a private-use redirect is '<scheme>:/<path>' with one slash") }
                create(scheme, null, rest, value)
            }
        }

        private fun create(scheme: String, host: String?, path: String, value: String): AndroidRedirect {

            require(path.length > 1 && PATH.matches(path) && !path.contains("..") && !path.contains("//")) {
                invalid(value, "needs a plain path of letters, digits and '-._~/', for example '/oauth2redirect'")
            }
            return AndroidRedirect(scheme, host, path)
        }

        private fun invalid(value: String, rule: String): String =
            "ultimaNexusJvm.android.redirectUri '$value' $rule."
    }
}
