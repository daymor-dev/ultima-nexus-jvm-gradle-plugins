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

import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

/**
 * The documentation plugins (and the Antora and node Gradle plugins they apply) configure a project and list all
 * of its tasks under Isolated Projects. Recorded status: docs/modules/ROOT/pages/isolated-projects.adoc.
 */
class IsolatedProjectsDocumentationTest {

    @TempDir
    lateinit var tempDir: File

    @ParameterizedTest
    @ValueSource(
        strings = [
            "dev.daymor.ultimanexus.jvm.gradle.feature.antora",
            "dev.daymor.ultimanexus.jvm.gradle.feature.antora-ui",
            "dev.daymor.ultimanexus.jvm.gradle.bundle.documentation"
        ]
    )
    fun `the plugin configures and lists its tasks under isolated projects`(pluginId: String) {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-docs\"")
            .withBuildScript("plugins { id(\"$pluginId\") }")

        val result = fixture.buildIsolated("tasks", "--all")

        assertThat(fixture.isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }
}
