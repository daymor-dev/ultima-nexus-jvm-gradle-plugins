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

package dev.daymor.ultimanexus.jvm.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.Properties

/**
 * The compatibility declaration the Gradle Plugin Portal shows, written by the plugin-publish convention into each
 * plugin descriptor: Isolated Projects is declared supported exactly for the plugins listed in
 * `isolatedProjects.compatiblePlugins` of this module (each has a TestKit test), and unsupported for the others.
 */
class IsolatedProjectsDeclarationTest {

    private fun descriptor(suffix: String): Properties {
        val resource = "/META-INF/gradle-plugins/dev.daymor.ultimanexus.jvm.gradle.$suffix.properties"
        val stream = requireNotNull(javaClass.getResourceAsStream(resource)) { "No plugin descriptor $resource" }
        return Properties().apply { stream.use { load(it) } }
    }

    @Test
    fun `the complete settings bundle and the aggregation plugin are declared compatible`() {
        listOf("bundle.ultima-nexus-jvm-complete", "feature.aggregation", "bundle.ultima-nexus-jvm-application")
            .forEach { suffix ->
                assertThat(descriptor(suffix).getProperty("compatibility.feature.isolated-projects"))
                    .`as`(suffix)
                    .isEqualTo("DECLARED_SUPPORTED")
            }
    }

    @Test
    fun `a plugin without an Isolated Projects test is declared unsupported`() {
        assertThat(descriptor("bundle.starter").getProperty("compatibility.feature.isolated-projects"))
            .isEqualTo("DECLARED_UNSUPPORTED")
    }
}
