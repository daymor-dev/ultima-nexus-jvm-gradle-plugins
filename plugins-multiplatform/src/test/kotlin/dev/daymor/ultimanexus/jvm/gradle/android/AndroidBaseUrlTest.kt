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

class AndroidBaseUrlTest {

    @Test
    fun `an https address is accepted and quoted as a Java literal`() {
        val url = AndroidBaseUrl.validate(" https://api.example.com/api ", emptyList())

        assertThat(url).isEqualTo("https://api.example.com/api")
        assertThat(AndroidBaseUrl.literal(url)).isEqualTo("\"https://api.example.com/api\"")
    }

    @Test
    fun `cleartext is accepted only to a host the network security configuration permits`() {
        assertThat(AndroidBaseUrl.validate("http://localhost:8080/api", listOf("localhost"))).isEqualTo("http://localhost:8080/api")
        assertThatThrownBy { AndroidBaseUrl.validate("http://localhost:8080/api", emptyList()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("cleartextHosts")
        assertThatThrownBy { AndroidBaseUrl.validate("http://api.example.com", listOf("localhost")) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "api.example.com", "ftp://example.com", "https://", "https://user:secret@example.com/api",
            "https://example.com/a b", "https://example.com/\"", "https://example.com/\\", "https://exa mple.com",
            "javascript:alert(1)",
        ]
    )
    fun `a malformed, credentialed or non-http address is refused`(raw: String) {
        assertThatThrownBy { AndroidBaseUrl.validate(raw, listOf("localhost")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.android.baseUrl")
    }

    @Test
    fun `an overlong address is refused`() {
        val raw = "https://example.com/" + "a".repeat(AndroidBaseUrl.MAX_LENGTH)

        assertThatThrownBy { AndroidBaseUrl.validate(raw, emptyList()) }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
