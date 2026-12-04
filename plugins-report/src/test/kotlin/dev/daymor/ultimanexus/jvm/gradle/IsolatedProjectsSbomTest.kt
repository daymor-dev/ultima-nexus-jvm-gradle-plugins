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
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The CycloneDX plugin cannot aggregate from the root project under Isolated Projects (upstream
 * CycloneDX/cyclonedx-gradle-plugin#847, #848). The SBOM plugin therefore leaves the root out, and the second test
 * pins the upstream defect: when it starts to pass, remove the guard in `report.sbom` and this class's first test.
 */
class IsolatedProjectsSbomTest {

    @TempDir
    lateinit var tempDir: File

    private val sbomPlugin = "dev.daymor.ultimanexus.jvm.gradle.report.sbom"

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun project(rootScript: String) {
        fixture()
            .withSettings("rootProject.name = \"sbom-fixture\"\ninclude(\"lib\")")
            .withBuildScript(rootScript)
            .withSubproject("lib", "plugins {\n    `java-library`\n    id(\"$sbomPlugin\")\n}")
    }

    @Test
    fun `the sbom plugin configures the root and the subprojects under isolated projects`() {
        project("plugins { `java-library`\n    id(\"$sbomPlugin\") }")

        val result = fixture().buildIsolated(":tasks", ":lib:tasks")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
    }

    @Test
    fun `the unguarded CycloneDX plugin on the root project still violates isolated projects upstream`() {
        project("plugins { id(\"org.cyclonedx.bom\") }")

        val result = fixture().isolatedProjectsRunner(":tasks", ":lib:tasks").buildAndFail()

        assertThat(result.output).contains("cannot access 'Project.configurations'")
    }
}
