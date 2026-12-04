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

import javax.xml.parsers.DocumentBuilderFactory
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class AndroidNetworkSecurityConfigTest {

    @Test
    fun `no hosts means no exception at all, which is the safe default`() {
        assertThat(AndroidNetworkSecurityConfig.parseHosts(null)).isEmpty()
        assertThat(AndroidNetworkSecurityConfig.parseHosts("  , ")).isEmpty()
    }

    @Test
    fun `hosts are trimmed, lower-cased and de-duplicated in order`() {
        assertThat(AndroidNetworkSecurityConfig.parseHosts(" LocalHost, 127.0.0.1 ,localhost,10.0.2.2"))
            .containsExactly("localhost", "127.0.0.1", "10.0.2.2")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "*", "*.example.com", "http://localhost", "localhost:8080", "example.com/path", "0.0.0.0", "256.1.1.1",
            "exa mple.com", "-bad.com", "bad-.com", "under_score.com", "::1",
        ]
    )
    fun `a wildcard, scheme, port, path or odd address is refused`(host: String) {
        assertThatThrownBy { AndroidNetworkSecurityConfig.parseHosts(host) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.android.cleartextHosts")
    }

    @Test
    fun `more hosts than a development exception needs are refused`() {
        val many = (1..AndroidNetworkSecurityConfig.MAX_HOSTS + 1).joinToString(",") { "host$it.example.com" }

        assertThatThrownBy { AndroidNetworkSecurityConfig.parseHosts(many) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the configuration permits cleartext to the named hosts only, without sub-domains`() {
        val xml = AndroidNetworkSecurityConfig.render(listOf("localhost", "127.0.0.1"))
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        val domains = document.getElementsByTagName("domain")

        assertThat(document.documentElement.tagName).isEqualTo("network-security-config")
        assertThat((0 until domains.length).map { domains.item(it).textContent }).containsExactly("localhost", "127.0.0.1")
        assertThat((0 until domains.length).map { domains.item(it).attributes.getNamedItem("includeSubdomains").nodeValue })
            .containsOnly("false")
        assertThat(xml).doesNotContain("base-config").doesNotContain("*")
    }

    @Test
    fun `rendering refuses an empty or unvalidated list`() {
        assertThatThrownBy { AndroidNetworkSecurityConfig.render(emptyList()) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { AndroidNetworkSecurityConfig.render(listOf("<x>")) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the manifest reference and the file path agree`() {
        assertThat(AndroidNetworkSecurityConfig.MANIFEST_REFERENCE).isEqualTo("@xml/network_security_config")
        assertThat(AndroidNetworkSecurityConfig.RESOURCE_PATH).isEqualTo("xml/network_security_config.xml")
    }
}
