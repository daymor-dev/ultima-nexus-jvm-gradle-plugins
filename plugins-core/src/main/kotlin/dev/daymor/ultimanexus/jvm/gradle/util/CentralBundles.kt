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
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.TaskProvider

/** Registers the Maven Central bundle task (see [CentralBundlesTask]) on a project. */
object CentralBundles {

    const val TASK_NAME = "centralBundles"

    /** The task of the Central Portal upload that nmcp registers: one bundle, so it needs the size guard. */
    private const val SINGLE_BUNDLE_UPLOAD_TASK = "publishAggregationToCentralPortal"

    /**
     * Registers a [CentralBundlesTask] named [name] that bundles [source] into `build/central-bundles`.
     * The limit comes from the Gradle property `centralBundleMaxMegabytes` (default 900, at most 1000).
     */
    fun register(
        project: Project,
        source: FileCollection,
        name: String = TASK_NAME,
        onlyVersion: String? = null
    ): TaskProvider<CentralBundlesTask> =
        project.tasks.register(name, CentralBundlesTask::class.java) {
            group = Defaults.TaskGroup.PUBLISHING_OTHER
            description = "Zip the signed publications into Maven Central bundles of at most " +
                "${CentralBundlePlanner.DEFAULT_MAX_MEGABYTES} MB each (property " +
                "${PropertyKeys.Publish.CENTRAL_BUNDLE_MAX_MEGABYTES}), in dependency order"
            publications.from(source)
            if (onlyVersion != null) version.set(onlyVersion)
            maxMegabytes.set(
                project.providers.gradleProperty(PropertyKeys.Publish.CENTRAL_BUNDLE_MAX_MEGABYTES)
                    .map { it.trim().toIntOrNull() ?: throw GradleException(BAD_LIMIT + it) }
                    .orElse(CentralBundlePlanner.DEFAULT_MAX_MEGABYTES)
            )
            outputDirectory.set(project.layout.buildDirectory.dir("central-bundles"))
        }

    /**
     * Makes the single-bundle upload of nmcp (`publishAggregationToCentralPortal`) fail before it uploads when the
     * publications exceed Maven Central's 1 GB limit, naming [TASK_NAME] and the upload helper instead.
     */
    fun guardSingleBundleUpload(project: Project, publications: FileCollection) {
        project.tasks.matching { it.name == SINGLE_BUNDLE_UPLOAD_TASK }.configureEach {
            doFirst {
                val bytes = publications.files.filter { it.isFile }.sumOf { it.length() }
                if (bytes > CentralBundlePlanner.CENTRAL_LIMIT_BYTES) {
                    throw GradleException(
                        "The publications are ${bytes / CentralBundlePlanner.BYTES_PER_MEGABYTE} MB, above the " +
                            "1 GB limit of one Maven Central bundle. Run ./gradlew $TASK_NAME and upload the " +
                            "bundles in order with build/central-bundles/${CentralBundlesTask.UPLOAD_SCRIPT}."
                    )
                }
            }
        }
    }

    private const val BAD_LIMIT = "centralBundleMaxMegabytes must be a whole number of megabytes, not: "
}
