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

import dev.daymor.ultimanexus.jvm.gradle.util.QualityFinding
import dev.daymor.ultimanexus.jvm.gradle.util.QualityReportParsers
import dev.daymor.ultimanexus.jvm.gradle.util.QualitySummary
import dev.daymor.ultimanexus.jvm.gradle.util.SarifWriter
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Merges the XML reports of Checkstyle, PMD and SpotBugs into one text summary and one SARIF log, and fails the
 * build when any tool reported a finding. It finalises the quality lifecycle tasks, which run the tools without
 * failing them, so one run shows every finding instead of the first tool's.
 */
@DisableCachingByDefault(because = "It reads reports other tasks wrote and fails the build, so a cached result would hide findings")
abstract class QualityReportTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val checkstyleReports: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val pmdReports: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val spotBugsReports: ConfigurableFileCollection

    /** Absolute tool paths are written relative to this directory. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    @get:OutputFile
    abstract val summaryFile: RegularFileProperty

    @get:OutputFile
    abstract val sarifFile: RegularFileProperty

    @TaskAction
    fun report() {
        val root = projectDirectory.get().asFile.absolutePath.replace('\\', '/') + "/"
        val sources = listOf(
            Triple(QualityReportParsers.CHECKSTYLE, checkstyleReports, QualityReportParsers::checkstyle),
            Triple(QualityReportParsers.PMD, pmdReports, QualityReportParsers::pmd),
            Triple(QualityReportParsers.SPOTBUGS, spotBugsReports, QualityReportParsers::spotBugs),
        )
        val tools = mutableListOf<String>()
        val findings = mutableListOf<QualityFinding>()
        sources.forEach { (tool, files, parse) ->
            val present = files.files.filter { it.isFile }
            if (present.isNotEmpty()) {
                tools += tool
                present.forEach { file -> findings += parse(file.readText(Charsets.UTF_8)).map { relativize(it, root) } }
            }
        }

        write(summaryFile.get().asFile, QualitySummary.render(findings, tools))
        write(sarifFile.get().asFile, SarifWriter.write(findings, tools))

        val blocking = findings.count { it.blocking }
        if (blocking > 0) {
            throw GradleException(
                "Quality tools reported $blocking finding(s). Summary: ${summaryFile.get().asFile}, " +
                    "SARIF: ${sarifFile.get().asFile}",
            )
        }
    }

    private fun relativize(finding: QualityFinding, root: String): QualityFinding =
        finding.file?.replace('\\', '/')?.let { finding.copy(file = it.removePrefix(root)) } ?: finding

    private fun write(target: File, text: String) {
        target.parentFile.mkdirs()
        target.writeText(text, Charsets.UTF_8)
    }
}
