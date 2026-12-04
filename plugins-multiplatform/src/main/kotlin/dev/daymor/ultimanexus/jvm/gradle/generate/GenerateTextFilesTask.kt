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

package dev.daymor.ultimanexus.jvm.gradle.generate

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Writes small text files, given as `relative path -> content`, under one output directory.
 *
 * The content is computed (and validated) at configuration time by pure functions that have unit tests, so this task is
 * only the write: a bad property fails the build before any task runs, with the property named. Output lives in the
 * build directory and is registered as a source, never written into `src/`, where a generated file would be committed,
 * drift from the properties that produced it, and read as hand-written.
 */
@DisableCachingByDefault(because = "Writing a few small files is cheaper than restoring them from a cache")
abstract class GenerateTextFilesTask : DefaultTask() {

    /** Relative path (forward slashes, no `..`) to file content. */
    @get:Input
    abstract val files: MapProperty<String, String>

    /** The directory the files are written under; cleaned first, so a removed file does not linger. */
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    /** Writes the files. */
    @TaskAction
    fun generate() {
        val root = outputDirectory.get().asFile.canonicalFile
        root.deleteRecursively()
        root.mkdirs()

        files.get().forEach { (relative, content) ->
            val target = File(root, relative).canonicalFile

            require(target.toPath().startsWith(root.toPath())) { "Refusing to write '$relative' outside $root." }
            target.parentFile.mkdirs()
            target.writeText(content)
        }
    }
}
