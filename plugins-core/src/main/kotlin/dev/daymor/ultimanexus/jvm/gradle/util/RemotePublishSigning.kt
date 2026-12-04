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
import org.gradle.api.provider.Provider
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository

/**
 * Signing is only mandatory for an upload to a remote repository, never for a local publish.
 *
 * The signing plugin's `required` flag used to be decided from the task graph (`gradle.taskGraph`), which is
 * build-scoped state that neither the configuration cache nor Isolated Projects allow a project to read. The
 * signing tasks are now always optional (they sign whenever a key is configured and are skipped otherwise), and
 * every upload task checks the configured key just before it runs. A remote publish without a key therefore
 * fails before anything is uploaded, exactly as a required signing task did, while `publishToMavenLocal` on a
 * machine with no key still works.
 */
object RemotePublishSigning {

    /** Fails each [PublishToMavenRepository] task of [project] before it uploads when [signingKey] is blank. */
    fun requireKeyForUploads(project: Project, signingKey: Provider<String>) {
        val hasKey: Provider<Boolean> = signingKey.map { it.isNotBlank() }.orElse(false)
        project.tasks.withType(PublishToMavenRepository::class.java).configureEach {
            doFirst {
                check(hasKey.get()) { MESSAGE }
            }
        }
    }

    const val MESSAGE: String =
        "Publishing to a remote repository requires signing, but no signing key is configured: set the Gradle " +
            "property signingKey (or the environment variable SIGNINGKEY) and its password."
}
