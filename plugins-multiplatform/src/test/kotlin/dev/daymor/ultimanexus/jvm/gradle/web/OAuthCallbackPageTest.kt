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

class OAuthCallbackPageTest {

    @Test
    fun `the page posts its own address on the channel the framework listens on, then closes`() {
        val html = OAuthCallbackPage.render("Tickets", OAuthCallbackPage.channel(Defaults.WebApp.DEFAULT_OAUTH_CALLBACK_CHANNEL))

        assertThat(html).contains("new BroadcastChannel(\"federated-sign-in\")")
            .contains("channel.postMessage(window.location.href);")
            .contains("window.close();")
    }

    @Test
    fun `the page sends no referrer, because its address carries a one-time code`() {
        assertThat(OAuthCallbackPage.render("Tickets", "federated-sign-in"))
            .contains("<meta name=\"referrer\" content=\"no-referrer\">")
    }

    @Test
    fun `the page loads nothing else and the title cannot break out of its element`() {
        val html = OAuthCallbackPage.render("A </title><script>alert(1)</script> & B", "ch")

        assertThat(html).doesNotContain("<script>alert").doesNotContain(" src=").doesNotContain("href=")
        assertThat(html).contains("A &lt;/title&gt;&lt;script&gt;alert(1)&lt;/script&gt; &amp; B")
        assertThat(html.windowed("<script>".length).count { it == "<script>" }).isEqualTo(1)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "a b", "a\"b", "a');alert(1);('", "a/b", "é"])
    fun `a channel name that could end the script string is refused`(raw: String) {
        assertThatThrownBy { OAuthCallbackPage.channel(raw) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.web.oauthCallbackChannel")
    }

    @Test
    fun `an overlong channel name is refused`() {
        assertThatThrownBy { OAuthCallbackPage.channel("a".repeat(OAuthCallbackPage.MAX_CHANNEL_LENGTH + 1)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
