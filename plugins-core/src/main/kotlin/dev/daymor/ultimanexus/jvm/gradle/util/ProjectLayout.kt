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

import org.gradle.api.Project

/**
 * Which projects the build has, and where they live, for plugins that must not look at other projects.
 *
 * Isolated Projects forbids one project from enumerating or inspecting another (`rootProject.findProject`,
 * `project(path).projectDir`, `subprojects`). The settings are the one place that knows the exact structure, so
 * the project-structure settings plugin publishes it to every project as the extra property [PROPERTY] (project
 * path and directory relative to the root, see [encode]) from a `gradle.lifecycle.beforeProject` action. A
 * project plugin reads it with [includedProjects]. A build whose settings do not use that plugin falls back to
 * the same directory scan that plugin includes projects with ([ProjectDiscovery.candidateDirectories]).
 */
object ProjectLayout {

    /** The extra property that carries the encoded layout. */
    const val PROPERTY = "ultimaNexus.projectLayout"

    private const val ENTRY_SEPARATOR = ","
    private const val PATH_SEPARATOR = "|"

    /** `:a|dir/a,:b|dir/b`: the included projects other than the root, each with its directory below the root. */
    fun encode(projects: Map<String, String>): String =
        projects.entries.joinToString(ENTRY_SEPARATOR) { "${it.key}$PATH_SEPARATOR${it.value}" }

    /** The inverse of [encode]; a blank value is a build with no subprojects. */
    fun parse(value: String): Map<String, String> =
        value.split(ENTRY_SEPARATOR).filter { it.isNotBlank() }.associate {
            it.substringBefore(PATH_SEPARATOR) to it.substringAfter(PATH_SEPARATOR)
        }

    /** The subprojects of the build (project path to directory relative to the root project), sorted by path. */
    fun includedProjects(project: Project): Map<String, String> {
        val published = project.findProperty(PROPERTY)?.toString()
        val projects = if (published != null) {
            parse(published)
        } else {
            ProjectDiscovery.candidateDirectories(project.providers, project.isolated.rootProject.projectDirectory)
                .associateBy { ProjectDiscovery.projectPath(it) }
        }
        return projects.toSortedMap()
    }

    /**
     * [path] resolved against the root project directory (an absolute path stays as it is): the replacement for
     * `rootProject.file(path)`, which Isolated Projects rejects as access to another project.
     */
    fun rootFile(project: Project, path: String): java.io.File {
        val file = java.io.File(path)
        return if (file.isAbsolute) file else java.io.File(project.isolated.rootProject.projectDirectory.asFile, path)
    }

    /** The directory of the project with [path], relative to the root project, or null if there is no such project. */
    fun directoryOf(project: Project, path: String): String? = includedProjects(project)[path]
}
