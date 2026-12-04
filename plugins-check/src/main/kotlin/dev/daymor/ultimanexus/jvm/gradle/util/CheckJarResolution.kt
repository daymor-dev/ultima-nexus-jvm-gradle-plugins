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
import org.gradle.api.artifacts.Configuration

/** The outcome of resolving the quality-config artifact: the jar, or why there is none. */
class CheckJarResolution(val jar: File?, val failure: String?) {

    companion object {

        private const val CHECK_ARTIFACT_KEY = "ultima-nexus-jvm-check"

        /** Resolves the artifact and keeps the failure message that `resolveCheckJarOrNull` discards. */
        fun of(configuration: Configuration): CheckJarResolution =
            try {
                val jar = configuration.resolve().firstOrNull { it.name.contains(CHECK_ARTIFACT_KEY) }
                CheckJarResolution(jar, if (jar == null) "no $CHECK_ARTIFACT_KEY file in the resolved set" else null)
            } catch (e: RuntimeException) {
                CheckJarResolution(null, e.cause?.message ?: e.message)
            }
    }
}
