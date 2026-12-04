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
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Writes a `README.txt` into [outputDirectory] when [sources] holds no file, and leaves the directory empty
 * otherwise.
 *
 * Maven Central requires a sources jar and a javadoc jar for every component. A module without Java or Kotlin
 * sources (a starter or bundle that only carries dependencies) has nothing to put in either, and the javadoc task
 * has nothing to run on; this task supplies the placeholder content for the jar instead. The decision is made when
 * the task runs, so sources produced by another task are seen.
 */
@DisableCachingByDefault(because = "Generates a few placeholder files: restoring them from a cache costs more than writing them")
abstract class PlaceholderJarContentTask : DefaultTask() {

    /** The files the real jar would be made of. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    /** The text of the placeholder. */
    @get:Input
    abstract val text: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun write() {
        val directory = outputDirectory.get().asFile
        directory.deleteRecursively()
        directory.mkdirs()
        if (sources.asFileTree.isEmpty) {
            File(directory, README).writeText(text.get() + "\n", Charsets.UTF_8)
        }
    }

    companion object {
        const val README = "README.txt"
    }
}
