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

package dev.daymor.ultimanexus.jvm.gradle.util

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class JavacArgumentsTest {

    @Test
    fun `keeps explicit arguments then provider arguments in order`() {
        val args = JavacArguments.effective(listOf("-Xlint:all", "-Werror"), listOf("-Akey=value"), false, false, true)

        assertThat(args).containsExactly("-Xlint:all", "-Werror", "-Akey=value")
    }

    @Test
    fun `adds the flags Gradle derives from boolean options`() {
        val args = JavacArguments.effective(listOf("-parameters"), emptyList(), debug = true, deprecation = true, warnings = false)

        assertThat(args).containsExactly("-g", "-deprecation", "-nowarn", "-parameters")
    }

    @Test
    fun `does not repeat a flag that is already explicit`() {
        val args = JavacArguments.effective(listOf("-deprecation"), emptyList(), debug = false, deprecation = true, warnings = true)

        assertThat(args).containsExactly("-deprecation")
    }
}
