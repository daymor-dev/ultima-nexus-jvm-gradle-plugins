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

class DefaultsPersistenceTest {

    @Test
    fun `resolves the archetype default when no backend is named`() {
        assertThat(Defaults.UltimaNexusJvm.persistenceFor(Defaults.UltimaNexusJvm.Archetype.PERFORMANCE_BACKEND, null))
            .isEqualTo("r2dbc")
        assertThat(Defaults.UltimaNexusJvm.persistenceFor(Defaults.UltimaNexusJvm.Archetype.CLASSIC_BACKEND, null))
            .isEqualTo("jpa")
    }

    @Test
    fun `an explicitly named backend wins over the archetype default`() {
        assertThat(Defaults.UltimaNexusJvm.persistenceFor(Defaults.UltimaNexusJvm.Archetype.PERFORMANCE_BACKEND, "jooq"))
            .isEqualTo("jooq")
    }

    @Test
    fun `a blank backend is treated as unset`() {
        assertThat(Defaults.UltimaNexusJvm.persistenceFor(Defaults.UltimaNexusJvm.Archetype.PERFORMANCE_BACKEND, "  "))
            .isEqualTo("r2dbc")
    }

    @Test
    fun `an archetype that assembles no store still resolves a named backend`() {
        assertThat(Defaults.UltimaNexusJvm.persistenceFor("none", null)).isNull()
        assertThat(Defaults.UltimaNexusJvm.persistenceFor("none", "jdbc")).isEqualTo("jdbc")
    }
}
