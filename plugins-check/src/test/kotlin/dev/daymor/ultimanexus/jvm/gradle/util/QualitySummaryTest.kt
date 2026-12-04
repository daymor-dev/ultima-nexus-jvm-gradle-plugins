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

class QualitySummaryTest {

    @Test
    fun `counts findings per tool and lists each on one line`() {
        val findings = listOf(
            QualityFinding("Checkstyle", "UnusedImports", QualityFinding.Level.ERROR, "Unused import", "A.java", 3, 8),
            QualityFinding("SpotBugs", "DM_EXIT", QualityFinding.Level.WARNING, "exit", null, null, null),
        )

        val text = QualitySummary.render(findings, listOf("Checkstyle", "PMD", "SpotBugs"))

        assertThat(text).startsWith("Checkstyle: 1 finding(s)\nPMD: 0 finding(s)\nSpotBugs: 1 finding(s)\nTotal: 2\n")
        assertThat(text).contains("A.java:3 [Checkstyle/UnusedImports] Unused import")
        assertThat(text).contains("- [SpotBugs/DM_EXIT] exit")
    }

    @Test
    fun `a clean run has counts only`() {
        assertThat(QualitySummary.render(emptyList(), listOf("PMD"))).isEqualTo("PMD: 0 finding(s)\nTotal: 0\n")
    }
}
