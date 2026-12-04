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

/**
 * Which source sets the slow analysers cover. Pure functions, so the choice is unit-tested without Gradle.
 *
 * SpotBugs reads bytecode and costs the most per source set; by default it runs on `main` only. Dependency
 * analysis reads every source set's classpath; by default it covers `main` and `test` only. A project opts
 * further source sets in through `spotbugs.additionalSourceSets` and `dependencyAnalysis.includeSourceSets`.
 */
object QualitySourceSets {

    private const val SPOTBUGS_TASK_PREFIX = "spotbugs"

    /** Splits a comma-separated property value into trimmed, non-empty names. */
    fun parseList(raw: String?): Set<String> =
        raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

    /** The source set a SpotBugs task analyses (`spotbugsIntegrationTest` is `integrationTest`), or null. */
    fun sourceSetOfSpotBugsTask(taskName: String): String? =
        taskName.takeIf { it.startsWith(SPOTBUGS_TASK_PREFIX) && it.length > SPOTBUGS_TASK_PREFIX.length }
            ?.removePrefix(SPOTBUGS_TASK_PREFIX)
            ?.replaceFirstChar { it.lowercase() }

    /** Whether the SpotBugs task of this name stays enabled: `main` plus the opted-in source sets. */
    fun spotBugsTaskEnabled(taskName: String, additional: Set<String>): Boolean {

        val sourceSet = sourceSetOfSpotBugsTask(taskName) ?: return true
        return sourceSet in Defaults.SPOTBUGS_DEFAULT_SOURCE_SETS || sourceSet in additional
    }

    /** The source sets dependency analysis must skip: every one that is neither a default nor opted in. */
    fun dependencyAnalysisIgnored(allSourceSets: Collection<String>, included: Set<String>): Set<String> =
        allSourceSets.filterNot { it in Defaults.DEPENDENCY_ANALYSIS_DEFAULT_SOURCE_SETS || it in included }.toSet()
}
