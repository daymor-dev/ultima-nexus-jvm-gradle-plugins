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
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin

object TaskConfigUtils {

    fun Project.addToQualityGates(taskName: String) {
        tasks.named("qualityCheck") { dependsOn(tasks.named(taskName)) }
        tasks.named("qualityGate") { dependsOn(tasks.named(taskName)) }
    }

    /**
     * Registers the task in the `qualityFast` lifecycle only (fast feedback loop: formatting, style
     * and compiler checks). Use [addToQualityGates] for tasks that belong to the full gate.
     */
    fun Project.addToQualityFast(taskName: String) {
        tasks.named("qualityFast") { dependsOn(tasks.named(taskName)) }
    }

    /**
     * Registers the task in `qualityFast`, `qualityCheck` and `qualityGate`. Use for cheap checks
     * that are part of both the fast loop and the full gate.
     */
    fun Project.addToQualityFastAndGates(taskName: String) {
        addToQualityFast(taskName)
        addToQualityGates(taskName)
    }

    inline fun <reified T : DefaultTask> Project.configureAllCheckTasksWithJavaPlugin(
        mainTaskGroup: String = Defaults.TaskGroup.VERIFICATION,
        addToFast: Boolean = false,
    ) {
        plugins.withType(JavaPlugin::class.java) {
            tasks.withType(T::class.java).configureEach {
                if (name.endsWith("Main")) {
                    group = mainTaskGroup
                }
            }
            tasks.named("qualityCheck") { dependsOn(tasks.withType(T::class.java)) }
            tasks.named("qualityGate") { dependsOn(tasks.withType(T::class.java)) }
            if (addToFast) {
                tasks.named("qualityFast") { dependsOn(tasks.withType(T::class.java)) }
            }
        }
    }
}
