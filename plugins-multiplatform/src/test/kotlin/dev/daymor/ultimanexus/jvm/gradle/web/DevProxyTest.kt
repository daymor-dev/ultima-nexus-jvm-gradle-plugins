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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class DevProxyTest {

    @Test
    fun `the default is the API prefix, which a relative client path needs in development`() {
        assertThat(DevProxy.parseContexts(Defaults.WebApp.DEFAULT_DEV_PROXY_CONTEXT)).containsExactly("/api/")
    }

    @Test
    fun `several contexts are accepted, completed with a trailing slash and de-duplicated`() {
        assertThat(DevProxy.parseContexts(" /api , /oauth2/ ,/login/oauth2, /api/ "))
            .containsExactly("/api/", "/oauth2/", "/login/oauth2/")
    }

    @Test
    fun `a blank value turns forwarding off`() {
        assertThat(DevProxy.parseContexts("")).isEmpty()
        assertThat(DevProxy.parseContexts(null)).isEmpty()
        assertThat(DevProxy.parseContexts(" , ")).isEmpty()
    }

    @ParameterizedTest
    @ValueSource(strings = ["/", "api", "/api/*", "/api?x=1", "http://host/api", "/a b", "//api", "/api//x", "/ap\"i"])
    fun `the root, a wildcard, a host or an odd path is refused with the property named`(raw: String) {
        assertThatThrownBy { DevProxy.parseContexts(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.web.devProxyContext")
    }

    @Test
    fun `too many contexts are refused`() {
        val many = (1..DevProxy.MAX_CONTEXTS + 1).joinToString(",") { "/p$it/" }

        assertThatThrownBy { DevProxy.parseContexts(many) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the sign-in routes end in a slash, so the application's own callback page is not forwarded`() {
        assertThat(Defaults.WebApp.SIGN_IN_PROXY_CONTEXTS).allMatch { it.startsWith("/") && it.endsWith("/") }
        assertThat(Defaults.WebApp.SIGN_IN_PROXY_CONTEXTS.map { "/" + Defaults.WebApp.OAUTH_CALLBACK_FILE })
            .noneMatch { page -> Defaults.WebApp.SIGN_IN_PROXY_CONTEXTS.any { page.startsWith(it) } }
    }

    @Test
    fun `the default target is a bare origin`() {
        assertThat(DevProxy.parseTarget(Defaults.WebApp.DEFAULT_DEV_PROXY_TARGET)).isEqualTo("http://localhost:8080")
        assertThat(DevProxy.parseTarget(" https://backend.internal:8443/ ")).isEqualTo("https://backend.internal:8443")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "localhost:8080", "ftp://x", "http://", "http://u:p@host", "http://host/api", "http://host?x=1", "http://host#f", "not a uri"])
    fun `a target that is not a bare http origin is refused`(raw: String) {
        assertThatThrownBy { DevProxy.parseTarget(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.web.devProxyTarget")
    }
}
