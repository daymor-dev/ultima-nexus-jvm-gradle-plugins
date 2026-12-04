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

class QualitySourceSetsTest {

    @Test
    fun `parses a comma separated list ignoring blanks`() {
        assertThat(QualitySourceSets.parseList(" integrationTest, ,functionalTest ")).containsExactlyInAnyOrder("integrationTest", "functionalTest")
        assertThat(QualitySourceSets.parseList(null)).isEmpty()
    }

    @Test
    fun `maps a SpotBugs task name to its source set`() {
        assertThat(QualitySourceSets.sourceSetOfSpotBugsTask("spotbugsMain")).isEqualTo("main")
        assertThat(QualitySourceSets.sourceSetOfSpotBugsTask("spotbugsIntegrationTest")).isEqualTo("integrationTest")
        assertThat(QualitySourceSets.sourceSetOfSpotBugsTask("spotbugs")).isNull()
        assertThat(QualitySourceSets.sourceSetOfSpotBugsTask("pmdMain")).isNull()
    }

    @Test
    fun `SpotBugs runs on main only by default`() {
        assertThat(QualitySourceSets.spotBugsTaskEnabled("spotbugsMain", emptySet())).isTrue()
        assertThat(QualitySourceSets.spotBugsTaskEnabled("spotbugsTest", emptySet())).isFalse()
        assertThat(QualitySourceSets.spotBugsTaskEnabled("spotbugsAot", emptySet())).isFalse()
    }

    @Test
    fun `SpotBugs runs on an opted in source set`() {
        assertThat(QualitySourceSets.spotBugsTaskEnabled("spotbugsTest", setOf("test"))).isTrue()
        assertThat(QualitySourceSets.spotBugsTaskEnabled("spotbugsFunctionalTest", setOf("test"))).isFalse()
    }

    @Test
    fun `dependency analysis ignores everything but main and test by default`() {
        val all = listOf("main", "test", "integrationTest", "functionalTest", "aot")

        assertThat(QualitySourceSets.dependencyAnalysisIgnored(all, emptySet()))
            .containsExactlyInAnyOrder("integrationTest", "functionalTest", "aot")
    }

    @Test
    fun `dependency analysis keeps an opted in source set`() {
        val all = listOf("main", "test", "integrationTest")

        assertThat(QualitySourceSets.dependencyAnalysisIgnored(all, setOf("integrationTest"))).isEmpty()
    }
}
