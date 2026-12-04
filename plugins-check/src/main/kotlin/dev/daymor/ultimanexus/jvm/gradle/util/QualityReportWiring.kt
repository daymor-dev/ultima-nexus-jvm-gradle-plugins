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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.task.QualityReportTask
import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider

/**
 * Registers `qualityReport` once per project, whichever of the Checkstyle, PMD and SpotBugs plugins is applied
 * first, and makes it the finaliser of the quality lifecycle tasks.
 */
object QualityReportWiring {

    const val TASK_NAME = "qualityReport"

    private val LIFECYCLE_TASKS = listOf("qualityFast", "qualityCheck", "qualityGate")

    fun register(project: Project): TaskProvider<QualityReportTask> {

        if (TASK_NAME in project.tasks.names) {
            return project.tasks.named(TASK_NAME, QualityReportTask::class.java)
        }
        val report = project.tasks.register(TASK_NAME, QualityReportTask::class.java) {
            group = Defaults.TaskGroup.VERIFICATION_OTHER
            description = "Merges the Checkstyle, PMD and SpotBugs reports into quality.sarif and summary.txt and " +
                "fails when any tool reported a finding."
            projectDirectory.set(project.layout.projectDirectory)
            summaryFile.set(project.layout.buildDirectory.file("reports/quality/summary.txt"))
            sarifFile.set(project.layout.buildDirectory.file("reports/quality/quality.sarif"))
        }
        LIFECYCLE_TASKS.forEach { name ->
            project.tasks.named(name).configure { finalizedBy(report) }
        }
        return report
    }
}
