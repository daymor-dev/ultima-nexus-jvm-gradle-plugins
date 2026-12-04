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

package dev.daymor.ultimanexus.jvm.gradle.task

import dev.daymor.ultimanexus.jvm.gradle.util.QualityReportWiring
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class QualityReportTaskTest {

    @TempDir
    lateinit var tempDir: File

    private fun project(): Project = ProjectBuilder.builder().withProjectDir(tempDir).build().also {
        it.tasks.register("qualityFast")
        it.tasks.register("qualityCheck")
        it.tasks.register("qualityGate")
    }

    private fun task(project: Project): QualityReportTask =
        QualityReportWiring.register(project).get()

    private val checkstyleXml = """
        <checkstyle version="10">
          <file name="${'$'}ROOT/src/main/java/A.java">
            <error line="3" column="8" severity="error" message="Unused import" source="x.UnusedImportsCheck"/>
          </file>
        </checkstyle>
    """.trimIndent()

    @Test
    fun `is the finaliser of the quality lifecycle tasks`() {
        val project = project()
        task(project)

        listOf("qualityFast", "qualityCheck", "qualityGate").forEach { name ->
            assertThat(project.tasks.getByName(name).finalizedBy.getDependencies(project.tasks.getByName(name)).map { it.name })
                .contains("qualityReport")
        }
    }

    @Test
    fun `registering twice yields the same task`() {
        val project = project()

        assertThat(task(project)).isSameAs(task(project))
    }

    @Test
    fun `writes the summary and SARIF and fails when a tool reported findings`() {
        val project = project()
        val task = task(project)
        val xml = File(tempDir, "checkstyle.xml").apply { writeText(checkstyleXml.replace("\$ROOT", tempDir.absolutePath)) }
        task.checkstyleReports.from(xml)

        assertThatThrownBy { task.report() }
            .isInstanceOf(GradleException::class.java)
            .hasMessageContaining("1 finding(s)")

        val summary = File(tempDir, "build/reports/quality/summary.txt").readText()
        assertThat(summary).contains("Checkstyle: 1 finding(s)").contains("src/main/java/A.java:3 [Checkstyle/UnusedImports]")
        assertThat(File(tempDir, "build/reports/quality/quality.sarif").readText())
            .contains("\"uri\": \"src/main/java/A.java\"")
    }

    @Test
    fun `succeeds and still writes the reports when nothing was reported`() {
        val project = project()
        val task = task(project)
        val xml = File(tempDir, "pmd.xml").apply { writeText("<pmd version=\"7\"/>") }
        task.pmdReports.from(xml, File(tempDir, "missing-spotbugs.xml"))
        task.spotBugsReports.from(File(tempDir, "missing-spotbugs.xml"))

        task.report()

        assertThat(File(tempDir, "build/reports/quality/summary.txt").readText()).isEqualTo("PMD: 0 finding(s)\nTotal: 0\n")
    }
}
