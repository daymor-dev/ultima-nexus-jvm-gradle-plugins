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

package dev.daymor.ultimanexus.jvm.gradle.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class DefaultsRepositoriesTest {

    @Test
    fun `an android application turns on google's repository`() {
        assertThat(Defaults.Repositories.GOOGLE_REPOSITORY_PLUGINS).contains("com.android.application")
    }

    @Test
    fun `a multiplatform module turns on google's repository`() {
        assertThat(Defaults.Repositories.GOOGLE_REPOSITORY_PLUGINS).contains("org.jetbrains.kotlin.multiplatform")
    }

    @Test
    fun `the aapt2 group an android build needs is among the patterns`() {
        assertThat(Defaults.Repositories.GOOGLE_GROUP_PATTERNS)
            .anyMatch { pattern -> "com.android.tools.build".matches(Regex(pattern)) }
    }
}
