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

import java.net.URI
import java.net.URISyntaxException

/**
 * The request paths the development server forwards to the backend, and where to.
 *
 * Validated at configuration time: the contexts end up in the webpack development server's configuration, and a wrong
 * one either forwards nothing (the application loads and every call answers 404) or forwards everything, including the
 * bundle itself.
 */
object DevProxy {

    /** More than this is a routing table, not a development convenience. */
    const val MAX_CONTEXTS: Int = 8

    private val CONTEXT = Regex("/[A-Za-z0-9._~-]+(/[A-Za-z0-9._~-]+)*/?")

    /**
     * Parses the comma-separated context list.
     *
     * Each context is matched by the development server as a plain prefix, so it must end in a slash: without one it
     * also forwards the application's own pages whose names start with it (`/api` would take `/api-docs.html`). A missing
     * trailing slash is added rather than refused, because the intent is unambiguous.
     *
     * @param raw the configured value; blank means forwarding is off.
     * @return the contexts, each starting and ending with a slash, distinct, in the order given.
     * @throws IllegalArgumentException for the root path, a wildcard, a query or anything but plain path characters.
     */
    fun parseContexts(raw: String?): List<String> {

        val contexts = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { entry ->
            require(entry != "/") {
                "ultimaNexusJvm.web.devProxyContext '/' would forward every request, the application's own bundle included."
            }
            require(CONTEXT.matches(entry)) {
                "ultimaNexusJvm.web.devProxyContext entry '$entry' must be a plain path such as /api/ " +
                    "(letters, digits and '-._~', no wildcard, query or host)."
            }
            if (entry.endsWith('/')) entry else "$entry/"
        }.distinct()

        require(contexts.size <= MAX_CONTEXTS) {
            "ultimaNexusJvm.web.devProxyContext names ${contexts.size} paths; at most $MAX_CONTEXTS are accepted."
        }
        return contexts
    }

    /**
     * Validates the forwarding target.
     *
     * @param raw the configured address.
     * @return the address without a trailing slash.
     * @throws IllegalArgumentException unless it is `http(s)://host[:port]`, with no credentials, path or query.
     */
    fun parseTarget(raw: String): String {

        val value = raw.trim()
        val uri = try {
            URI(value)
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("ultimaNexusJvm.web.devProxyTarget '$value' is not a valid URI (${e.reason}).", e)
        }
        val scheme = uri.scheme?.lowercase()

        require(scheme == "http" || scheme == "https") { "ultimaNexusJvm.web.devProxyTarget '$value' must start with http:// or https://." }
        require(!uri.host.isNullOrBlank()) { "ultimaNexusJvm.web.devProxyTarget '$value' has no host." }
        require(uri.userInfo == null) { "ultimaNexusJvm.web.devProxyTarget '$value' must not carry credentials." }
        require(uri.rawQuery == null && uri.rawFragment == null && (uri.rawPath.isNullOrEmpty() || uri.rawPath == "/")) {
            "ultimaNexusJvm.web.devProxyTarget '$value' must be a bare origin: no path, query or fragment."
        }
        return value.trimEnd('/')
    }
}
