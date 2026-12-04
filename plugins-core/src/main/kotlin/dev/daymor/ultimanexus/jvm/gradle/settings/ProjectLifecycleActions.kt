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

package dev.daymor.ultimanexus.jvm.gradle.settings

import org.gradle.api.IsolatedAction
import org.gradle.api.Project

/**
 * Per-project callbacks for `gradle.lifecycle.beforeProject` / `afterProject`, the Isolated Projects safe
 * replacement for `gradle.beforeProject` / `afterProject`.
 *
 * Gradle serialises such an action and runs it against each project on its own, so it must be a real class
 * whose captured state is plain serialisable data: a settings script lambda would capture the settings object
 * (build-scoped state), which Isolated Projects rejects. Each action here reads and changes only the project it
 * is handed.
 */
object ProjectLifecycleActions {

    /**
     * Copies shared properties into every project as extra properties, unless the project already has a
     * property of that name (a `gradle.properties` or `-P` value wins).
     *
     * `version` is a property every project has (it reads `unspecified` until set), so it is shared by assigning
     * it to a project that has not set its own, which makes one `version` entry in `shared.properties` the single
     * version of every module of a composite build.
     */
    class ShareProperties(private val properties: Map<String, String>) : IsolatedAction<Project> {
        override fun execute(target: Project) {
            properties.forEach { (key, value) ->
                if (key == VERSION_KEY) {
                    if (target.version == Project.DEFAULT_VERSION) {
                        target.version = value
                    }
                } else if (!target.hasProperty(key)) {
                    target.extensions.extraProperties[key] = value
                }
            }
        }

        private companion object {
            private const val serialVersionUID = 1L
            private const val VERSION_KEY = "version"
        }
    }

    /** Gives every project the encoded project layout (see `ProjectLayout`) as an extra property. */
    class PublishLayout(private val encodedLayout: String) : IsolatedAction<Project> {
        override fun execute(target: Project) {
            target.extensions.extraProperties[LAYOUT_PROPERTY] = encodedLayout
        }

        private companion object {
            private const val serialVersionUID = 1L
            private const val LAYOUT_PROPERTY = dev.daymor.ultimanexus.jvm.gradle.util.ProjectLayout.PROPERTY
        }
    }

    /**
     * Applies the root plugin to the root project, the platform plugin to the projects whose path is listed, and
     * the application bundle to every other project.
     */
    class ApplyBundles(
        private val rootPlugin: String,
        private val platformPlugin: String,
        private val defaultPlugin: String,
        private val platformPaths: Set<String>
    ) : IsolatedAction<Project> {
        override fun execute(target: Project) {
            val pluginId = when {
                target.path == ROOT_PATH -> rootPlugin
                target.path in platformPaths -> platformPlugin
                else -> defaultPlugin
            }
            target.pluginManager.apply(pluginId)
        }

        private companion object {
            private const val serialVersionUID = 1L
            private const val ROOT_PATH = ":"
        }
    }

    /** Moves the tasks whose name matches a prefix or an exact name into a task group. */
    class GroupTasks(
        private val prefixes: List<String>,
        private val names: List<String>,
        private val group: String
    ) : IsolatedAction<Project> {
        override fun execute(target: Project) {
            val taskGroup = group
            val taskPrefixes = prefixes
            val taskNames = names
            target.tasks.matching { task ->
                taskPrefixes.any { task.name.startsWith(it) } || task.name in taskNames
            }.configureEach { group = taskGroup }
        }

        private companion object {
            private const val serialVersionUID = 1L
        }
    }
}
