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

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class QualityConfigGuardTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `an existing custom file is fine`() {
        val file = File(tempDir, "checkstyle.xml").apply { writeText("<module/>") }

        assertThat(QualityConfigGuard.missingCustomFile("Checkstyle", "checkstyle.configFile", file)).isNull()
    }

    @Test
    fun `a missing custom file names the tool, the property and the path`() {
        val message = QualityConfigGuard.missingCustomFile(
            "Checkstyle", "checkstyle.configFile", File(tempDir, "nope.xml"),
        )

        assertThat(message).contains("Checkstyle", "checkstyle.configFile", "nope.xml", "does not exist")
    }

    @Test
    fun `no fallback is reported when the artifact resolved`() {
        assertThat(genericFallback(artifactResolved = true)).isNull()
    }

    @Test
    fun `no fallback is reported when the project has its own configuration`() {
        assertThat(genericFallback(hasCustomConfig = true)).isNull()
    }

    @Test
    fun `opting in silences the fallback`() {
        assertThat(genericFallback(allow = true)).isNull()
    }

    @Test
    fun `a silent fallback to generic defaults is reported with the way out`() {
        val message = genericFallback(failure = "Could not resolve dev.example:check")

        assertThat(message).contains("PMD", "generic defaults", "Could not resolve dev.example:check", "check.allowGenericDefaults=true")
    }

    @Test
    fun `the fail first action throws a GradleException with the message`() {
        val task = ProjectBuilder.builder().build().tasks.register("t").get()

        assertThatThrownBy { QualityConfigGuard.failFirst("boom").execute(task) }
            .isInstanceOf(GradleException::class.java)
            .hasMessage("boom")
    }

    private fun genericFallback(
        hasCustomConfig: Boolean = false,
        artifactResolved: Boolean = false,
        failure: String? = null,
        allow: Boolean = false,
    ): String? = QualityConfigGuard.genericFallback("PMD", hasCustomConfig, artifactResolved, failure, allow)
}
