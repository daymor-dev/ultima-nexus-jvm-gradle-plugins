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

import dev.daymor.ultimanexus.jvm.gradle.util.QualityToolsJson
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Merges the per-project fragments written by [ExportProjectQualityToolsTask] into the single, schema-versioned
 * export file. It only concatenates text: no project model is read, which keeps it compatible with the
 * configuration cache.
 */
@DisableCachingByDefault(because = "The output records absolute paths of the local machine")
abstract class ExportQualityToolsTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.ABSOLUTE)
    abstract val fragments: ConfigurableFileCollection

    @get:Input
    abstract val rootDirectory: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun export() {
        val documents = fragments.files.sortedBy { it.absolutePath }.map { it.readText(Charsets.UTF_8) }
        val out = outputFile.get().asFile
        out.parentFile.mkdirs()
        out.writeText(QualityToolsJson.aggregate(rootDirectory.get(), documents), Charsets.UTF_8)
        logger.lifecycle("Wrote {} project(s) to {}", documents.size, out)
    }
}
