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

class QualityLifecycleTest {

    @Test
    fun `recognises the three lifecycle tasks in any project`() {
        assertThat(QualityLifecycle.isRequested(listOf("qualityFast"))).isTrue()
        assertThat(QualityLifecycle.isRequested(listOf(":lib:qualityCheck"))).isTrue()
        assertThat(QualityLifecycle.isRequested(listOf("build", ":a:b:qualityGate"))).isTrue()
    }

    @Test
    fun `a single tool task is not a lifecycle request`() {
        assertThat(QualityLifecycle.isRequested(listOf("checkstyleMain", ":lib:pmdMain", "qualityReportX"))).isFalse()
        assertThat(QualityLifecycle.isRequested(emptyList())).isFalse()
    }

    @Test
    fun `SpotBugs is part of the check and gate lifecycles only`() {
        assertThat(QualityLifecycle.runsSpotBugs(listOf("qualityFast"))).isFalse()
        assertThat(QualityLifecycle.runsSpotBugs(listOf("qualityCheck"))).isTrue()
        assertThat(QualityLifecycle.runsSpotBugs(listOf(":lib:qualityGate"))).isTrue()
    }
}
