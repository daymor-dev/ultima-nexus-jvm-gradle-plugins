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

class QualityExportFilterTest {

    @Test
    fun `a missing or blank value selects every project`() {
        assertThat(QualityExportFilter.parse(null)).isNull()
        assertThat(QualityExportFilter.parse("  ")).isNull()
        assertThat(QualityExportFilter.parse(" , ")).isNull()
    }

    @Test
    fun `parses a comma separated list and adds a missing leading colon`() {
        assertThat(QualityExportFilter.parse(":a, :b:c ,d")).containsExactlyInAnyOrder(":a", ":b:c", ":d")
    }

    @Test
    fun `includes only the listed projects`() {
        val filter = QualityExportFilter.parse(":a,:b")

        assertThat(QualityExportFilter.includes(filter, ":a")).isTrue()
        assertThat(QualityExportFilter.includes(filter, ":c")).isFalse()
        assertThat(QualityExportFilter.includes(null, ":c")).isTrue()
    }
}
