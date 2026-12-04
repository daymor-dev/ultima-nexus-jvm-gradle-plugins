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

/**
 * Reads the requested task names to decide whether a quality lifecycle task was asked for.
 *
 * When one was, Checkstyle, PMD and SpotBugs report without failing their own task, so one run collects the
 * findings of every tool, and `qualityReport` fails the build once with the merged result. Run on their own the
 * tools fail as they always did. The start parameters are part of the configuration-cache key, so this is safe
 * to read while configuring.
 */
object QualityLifecycle {

    private val ANY_LIFECYCLE = setOf("qualityFast", "qualityCheck", "qualityGate")

    private val WITH_SPOTBUGS = setOf("qualityCheck", "qualityGate")

    private fun leaf(requested: String): String = requested.substringAfterLast(':')

    /** True when `qualityFast`, `qualityCheck` or `qualityGate` was requested, in any project. */
    fun isRequested(taskNames: Collection<String>): Boolean =
        taskNames.any { leaf(it) in ANY_LIFECYCLE }

    /** True when a lifecycle that runs SpotBugs (`qualityCheck`, `qualityGate`) was requested. */
    fun runsSpotBugs(taskNames: Collection<String>): Boolean =
        taskNames.any { leaf(it) in WITH_SPOTBUGS }
}
