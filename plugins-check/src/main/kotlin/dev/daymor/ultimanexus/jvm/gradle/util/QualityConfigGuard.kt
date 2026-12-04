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
import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Task

/**
 * Turns silent fallbacks to generic tool defaults into errors that say what to do.
 *
 * Without the quality-config artifact a tool still runs, but on defaults nobody chose: Checkstyle with no
 * ruleset, PMD with one bundled category, SpotBugs with no exclusion filter. A build that reports "no findings"
 * on that basis proves nothing, so the tool tasks fail first unless `check.allowGenericDefaults=true` says the
 * defaults are intended. The verdicts are strings so the check runs while configuring and the failure happens
 * only when a tool task executes (a `help` run offline still works).
 */
object QualityConfigGuard {

    const val ALLOW_PROPERTY = "check.allowGenericDefaults"

    /** The error for a custom configuration path whose file does not exist, or null when it exists. */
    fun missingCustomFile(tool: String, propertyKey: String, file: File): String? =
        if (file.exists()) {
            null
        } else {
            "$tool is configured with '$propertyKey' = '${file.path}', but that file does not exist. " +
                "Create it, correct the path, or remove the property to use the shared quality configuration."
        }

    /**
     * The error for a tool that would fall back to generic defaults, or null when it will not.
     *
     * @param hasCustomConfig the project names its own configuration for the tool.
     * @param artifactResolved the quality-config artifact was resolved.
     * @param resolutionFailure why resolution failed, when known.
     * @param allowGenericDefaults the project opted in with `check.allowGenericDefaults=true`.
     */
    fun genericFallback(
        tool: String,
        hasCustomConfig: Boolean,
        artifactResolved: Boolean,
        resolutionFailure: String?,
        allowGenericDefaults: Boolean,
    ): String? {
        if (hasCustomConfig || artifactResolved || allowGenericDefaults) {
            return null
        }
        val cause = resolutionFailure?.let { " Resolution failed: $it." } ?: ""
        return "$tool would run on generic defaults: the quality-config artifact (ultima-nexus-jvm-check) " +
            "could not be resolved and the project sets no configuration of its own.$cause " +
            "Check the repositories and network access so the artifact resolves, set the tool's own " +
            "configuration file property, or set '$ALLOW_PROPERTY=true' to accept the generic defaults."
    }

    /** Fails a tool task with [message] before the tool runs. Serialisable state is only the message. */
    fun failFirst(message: String): Action<Task> = FailFirst(message)

    private class FailFirst(private val message: String) : Action<Task> {
        override fun execute(task: Task) {
            throw GradleException(message)
        }
    }
}
