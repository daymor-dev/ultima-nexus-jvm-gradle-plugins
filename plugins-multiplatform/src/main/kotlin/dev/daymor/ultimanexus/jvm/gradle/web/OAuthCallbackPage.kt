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

package dev.daymor.ultimanexus.jvm.gradle.web

/**
 * The page a provider sign-in ends in, inside the popup the application opened.
 *
 * It hands its own address, which carries the one-time code, to the application over a `BroadcastChannel`, and closes
 * the popup. `window.opener` is not used: it is gone once the popup has visited a provider that sends
 * `Cross-Origin-Opener-Policy`. The framework's `PopupAuthorizationBrowser` listens on the same channel.
 *
 * The page sends no referrer, so the address with the code cannot leak in a request it makes, and it contains no other
 * script or resource.
 */
object OAuthCallbackPage {

    /** The longest channel name accepted. */
    const val MAX_CHANNEL_LENGTH: Int = 64

    private val CHANNEL = Regex("[A-Za-z0-9._-]+")

    /**
     * Validates a channel name, which is written into a script.
     *
     * @param raw the configured name.
     * @return the name.
     * @throws IllegalArgumentException unless it is 1-64 letters, digits and `._-`.
     */
    fun channel(raw: String): String {

        val value = raw.trim()

        require(value.length <= MAX_CHANNEL_LENGTH && CHANNEL.matches(value)) {
            "ultimaNexusJvm.web.oauthCallbackChannel '$value' must be 1-$MAX_CHANNEL_LENGTH letters, digits, '.', '_' or '-'."
        }
        return value
    }

    /**
     * The page source.
     *
     * @param title the document title.
     * @param channel a name returned by [channel].
     * @return the HTML.
     */
    fun render(title: String, channel: String): String =
        listOf(
            "<!doctype html>",
            "<html lang=\"en\">",
            "<head>",
            "    <meta charset=\"utf-8\">",
            "    <!-- The address carries a one-time code; no request from this page may pass it on. -->",
            "    <meta name=\"referrer\" content=\"no-referrer\">",
            "    <title>${title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")}</title>",
            "</head>",
            "<body>",
            "<script>",
            "    const channel = new BroadcastChannel(\"$channel\");",
            "    channel.postMessage(window.location.href);",
            "    channel.close();",
            "    window.close();",
            "</script>",
            "</body>",
            "</html>",
        ).joinToString("\n") + "\n"
}
