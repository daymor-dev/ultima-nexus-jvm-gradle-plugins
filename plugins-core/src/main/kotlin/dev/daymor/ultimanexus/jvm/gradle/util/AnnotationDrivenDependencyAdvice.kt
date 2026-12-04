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

import org.gradle.api.Action

/**
 * Filters the dependency-analysis advice that an annotation-driven project
 * always produces.
 *
 * A project whose code is generated references its framework types only from
 * emitted sources, which the analysis cannot observe: it sees a module holding
 * a few annotated declarations and reports every starter, auto-configuration
 * and annotation processor as unused. The exclusions below describe that
 * situation once, so no consuming build script has to carry them.
 *
 * The dependency-analysis plugin is optional and is applied by the consuming
 * build rather than by this module, so its extension is reached reflectively.
 * That also spans the two shapes it installs — the root extension in a
 * single-project build nests per-project configuration inside `all { }`, while
 * a subproject's extension already covers one project — neither of which
 * shares a supertype declaring `issues`.
 */
object AnnotationDrivenDependencyAdvice {

    private const val ISSUES_METHOD = "issues"

    private const val ALL_METHOD = "all"

    private const val PROJECT_METHOD = "project"

    private const val IGNORE_SOURCE_SET_METHOD = "ignoreSourceSet"

    private const val EXCLUDE_METHOD = "exclude"

    private const val EXCLUDE_REGEX_METHOD = "excludeRegex"

    /**
     * Matches every framework artefact.
     *
     * A starter exists to re-export other modules, so nothing in a
     * consumer's own sources ever names one — and in an annotation-driven
     * project the generated sources that DO name the framework are invisible
     * to the analysis. Matching the group rather than listing artefacts keeps
     * a new starter from being reported unused the day it ships.
     */
    private const val FRAMEWORK_COORDINATES = "^dev\\.daymor\\.ultimanexus\\.jvm:.*"

    private const val SEVERITY_METHOD = "severity"

    private const val IGNORE_SEVERITY = "ignore"

    /**
     * Applies the exclusions to the project's `dependencyAnalysis`
     * extension, doing nothing when the plugin is absent.
     *
     * @param extension     the `dependencyAnalysis` extension, or `null`.
     * @param unusedModules `group:artifact` coordinates never reported unused.
     * @param compileOnly   coordinates never reported as compile-only misuse.
     * @param processors    annotation processors never reported unused.
     */
    fun apply(
        extension: Any?,
        unusedModules: List<String>,
        compileOnly: List<String>,
        processors: List<String>,
    ) {
        val issues = extension?.let { methodTaking(it, ISSUES_METHOD) } ?: return

        issues.invoke(
            extension,
            actionOf { handler -> onHandler(handler, unusedModules, compileOnly, processors) }
        )
    }

    /**
     * Excludes coordinates from the incorrect-configuration category, for a
     * dependency whose declared scope is deliberate but which the analysis
     * cannot see used from the ABI.
     *
     * @param extension   the `dependencyAnalysis` extension, or `null`.
     * @param coordinates the `group:artifact` coordinates to exclude.
     */
    fun excludeIncorrectConfiguration(extension: Any?, coordinates: List<String>) {
        val issues = extension?.let { methodTaking(it, ISSUES_METHOD) } ?: return

        issues.invoke(
            extension,
            actionOf { handler -> onIncorrectConfigurationHandler(handler, coordinates) }
        )
    }

    /**
     * Tells the project's `dependencyAnalysis` extension to skip a source set, doing nothing when the plugin is
     * absent. Reflective like the rest of this object: a precompiled script that names the analysis classes loads
     * them from its own class loader, where the Kotlin Gradle plugin the analysis looks for is not visible, and the
     * analysis then refuses to configure Kotlin projects.
     *
     * @param extension     the `dependencyAnalysis` extension, or `null`.
     * @param projectPath   the path of the project that owns the extension (the root extension addresses by path).
     * @param sourceSetName the source set to skip.
     */
    fun ignoreSourceSet(extension: Any?, projectPath: String, sourceSetName: String) {
        val issues = extension?.let { methodTaking(it, ISSUES_METHOD) } ?: return

        issues.invoke(extension, actionOf { handler -> ignoreSourceSetOn(handler, projectPath, sourceSetName) })
    }

    private fun ignoreSourceSetOn(handler: Any, projectPath: String, sourceSetName: String) {
        val byPath = handler.javaClass.methods.firstOrNull { method ->
            method.name == PROJECT_METHOD &&
                method.parameterCount == 2 &&
                method.parameterTypes[0] == String::class.java &&
                method.parameterTypes[1] == Action::class.java
        }

        if (byPath != null) {
            byPath.invoke(handler, projectPath, actionOf { scoped -> ignoreSourceSetOn(scoped, projectPath, sourceSetName) })
            return
        }
        val names: Array<String> = arrayOf(sourceSetName)
        handler.javaClass.methods.firstOrNull { it.name == IGNORE_SOURCE_SET_METHOD && it.parameterCount == 1 }
            ?.invoke(handler, names)
    }

    private fun onIncorrectConfigurationHandler(handler: Any, coordinates: List<String>) {
        val all = methodTaking(handler, ALL_METHOD)

        if (all != null) {
            all.invoke(handler, actionOf { scoped -> onIncorrectConfigurationHandler(scoped, coordinates) })
            return
        }
        excludeOn(handler, "onIncorrectConfiguration", coordinates)
    }

    private fun onHandler(
        handler: Any,
        unusedModules: List<String>,
        compileOnly: List<String>,
        processors: List<String>,
    ) {
        val all = methodTaking(handler, ALL_METHOD)

        if (all != null) {
            all.invoke(handler, actionOf { scoped -> onHandler(scoped, unusedModules, compileOnly, processors) })
            return
        }

        excludeOn(handler, "onUnusedDependencies", unusedModules)
        excludeRegexOn(handler, "onUnusedDependencies", listOf(FRAMEWORK_COORDINATES))
        excludeOn(handler, "onCompileOnly", compileOnly)
        excludeOn(handler, "onUnusedAnnotationProcessors", processors)
        ignoreOn(handler, "onUsedTransitiveDependencies")
    }

    private fun excludeOn(handler: Any, category: String, coordinates: List<String>) {
        if (coordinates.isEmpty()) {
            return
        }

        methodTaking(handler, category)?.invoke(
            handler,
            actionOf { issue ->
                issue.javaClass.methods
                    .firstOrNull { method ->
                        method.name == EXCLUDE_METHOD &&
                            method.parameterCount == 1 &&
                            method.parameterTypes[0] == Array<String>::class.java
                    }
                    ?.invoke(issue, coordinates.toTypedArray() as Any)
            }
        )
    }

    private fun excludeRegexOn(handler: Any, category: String, patterns: List<String>) {
        methodTaking(handler, category)?.invoke(
            handler,
            actionOf { issue ->
                issue.javaClass.methods
                    .firstOrNull { method ->
                        method.name == EXCLUDE_REGEX_METHOD &&
                            method.parameterCount == 1 &&
                            method.parameterTypes[0] == Array<String>::class.java
                    }
                    ?.invoke(issue, patterns.toTypedArray() as Any)
            }
        )
    }

    private fun ignoreOn(handler: Any, category: String) {
        methodTaking(handler, category)?.invoke(
            handler,
            actionOf { issue ->
                runCatching {
                    issue.javaClass.methods
                        .firstOrNull { it.name == SEVERITY_METHOD && it.parameterCount == 1 }
                        ?.invoke(issue, IGNORE_SEVERITY)
                }
            }
        )
    }

    private fun methodTaking(target: Any, name: String) =
        target.javaClass.methods.firstOrNull { method ->
            method.name == name &&
                method.parameterCount == 1 &&
                method.parameterTypes[0] == Action::class.java
        }

    private fun actionOf(body: (Any) -> Unit): Action<Any> =
        object : Action<Any> {
            override fun execute(target: Any) = body(target)
        }
}
