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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class AndroidRedirectTest {

    @Test
    fun `a private-use reverse-domain scheme with a path is accepted`() {
        val redirect = AndroidRedirect.parse("com.example.tickets:/oauth2redirect")

        assertThat(redirect).isEqualTo(AndroidRedirect("com.example.tickets", null, "/oauth2redirect"))
        assertThat(redirect.verifiable).isFalse()
    }

    @Test
    fun `a claimed https link is accepted and can be verified`() {
        val redirect = AndroidRedirect.parse(" https://App.Example.com/auth/callback ")

        assertThat(redirect).isEqualTo(AndroidRedirect("https", "app.example.com", "/auth/callback"))
        assertThat(redirect.verifiable).isTrue()
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "   ",
            "oauth2redirect",
            "tickets:/oauth2redirect",
            "http://example.com/callback",
            "javascript:/alert",
            "file:///etc/passwd",
            "com.example.tickets:oauth2redirect",
            "com.example.tickets://oauth2redirect",
            "com.example.tickets:/",
            "com.example.tickets:/a?b=1",
            "com.example.tickets:/a#frag",
            "com.example.tickets:/a b",
            "com.example.tickets:/../x",
            "com.example.tickets:/a//b",
            "https://user@example.com/cb",
            "https://localhost/cb",
            "https://example.com:8443/cb",
            "https://example.com",
            "https:///cb",
            "https://exa_mple.com/cb",
        ]
    )
    fun `anything else is refused with the property named`(raw: String) {
        assertThatThrownBy { AndroidRedirect.parse(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.android.redirectUri")
    }

    @Test
    fun `an overlong value is refused`() {
        val raw = "com.example.tickets:/" + "a".repeat(AndroidRedirect.MAX_LENGTH)

        assertThatThrownBy { AndroidRedirect.parse(raw) }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
