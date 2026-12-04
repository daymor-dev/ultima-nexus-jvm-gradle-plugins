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

package dev.daymor.ultimanexus.jvm.gradle.multiplatform

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ClientStackTest {

    @Test
    fun `common code gets the content negotiation and the JSON codec, which no engine brings`() {
        assertThat(ClientStack.librariesFor("commonMain").map { it.catalogName })
            .containsExactly(
                CatalogLibrary.KTOR_CLIENT_CONTENT_NEGOTIATION,
                CatalogLibrary.KTOR_SERIALIZATION_KOTLINX_JSON,
            )
    }

    @Test
    fun `every target that can open a socket gets exactly one engine of its own`() {
        assertThat(ClientStack.librariesFor("jvmMain").map { it.catalogName })
            .containsExactly(CatalogLibrary.KTOR_CLIENT_OKHTTP)
        assertThat(ClientStack.librariesFor("androidMain").map { it.catalogName })
            .containsExactly(CatalogLibrary.KTOR_CLIENT_OKHTTP)
        assertThat(ClientStack.librariesFor("appleMain").map { it.catalogName })
            .containsExactly(CatalogLibrary.KTOR_CLIENT_DARWIN)
        assertThat(ClientStack.librariesFor("wasmJsMain").map { it.catalogName })
            .contains(CatalogLibrary.KTOR_CLIENT_JS)
    }

    @Test
    fun `an engine is never placed in commonMain, where it would fail every other target`() {
        assertThat(ClientStack.librariesFor("commonMain").map { it.catalogName })
            .noneMatch { it.startsWith("ktor-client-") && it != CatalogLibrary.KTOR_CLIENT_CONTENT_NEGOTIATION }
    }

    @Test
    fun `a source set the stack does not know gets nothing`() {
        assertThat(ClientStack.librariesFor("linuxMain")).isEmpty()
        assertThat(ClientStack.librariesFor("")).isEmpty()
    }

    @Test
    fun `every fallback is a pinned coordinate, so a build without a catalog is still reproducible`() {
        val coordinates = ClientStack.SOURCE_SETS.flatMap { ClientStack.librariesFor(it) }.map { it.fallback }

        assertThat(coordinates).isNotEmpty().allSatisfy { coordinate ->
            assertThat(coordinate.split(':')).hasSize(3).noneMatch { it.isBlank() || it == "latest.release" }
        }
        assertThat(coordinates).contains(Fallbacks.KTOR_CLIENT_JS)
    }

    @Test
    fun `a skipped source set gets no library, so an application can keep its own engine there`() {
        assertThat(ClientStack.librariesFor("jvmMain", setOf("jvmMain"))).isEmpty()
        assertThat(ClientStack.librariesFor("androidMain", setOf("jvmMain")).map { it.catalogName })
            .containsExactly(CatalogLibrary.KTOR_CLIENT_OKHTTP)
    }

    @Test
    fun `the skip list is parsed, and a name that is not a stack source set is refused`() {
        assertThat(ClientStack.parseSkip(" jvmMain , wasmJsMain ,")).containsExactlyInAnyOrder("jvmMain", "wasmJsMain")
        assertThat(ClientStack.parseSkip(null)).isEmpty()
        org.assertj.core.api.Assertions.assertThatThrownBy { ClientStack.parseSkip("jvmmain") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.multiplatform.clientStack.skip")
    }
}
