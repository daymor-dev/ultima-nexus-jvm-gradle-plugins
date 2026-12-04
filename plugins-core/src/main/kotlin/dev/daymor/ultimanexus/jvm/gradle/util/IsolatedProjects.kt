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

import org.gradle.api.provider.ProviderFactory

/**
 * Whether the build runs with Isolated Projects (`org.gradle.unsafe.isolated-projects`, as a system property or
 * in `gradle.properties`). Gradle offers no API for it in 9.8, so the switch is read the way it is set. Both reads are
 * declared configuration cache inputs.
 *
 * Only for the narrow guards around third-party plugins that Isolated Projects breaks (see
 * `docs/modules/ROOT/pages/isolated-projects.adoc`); our own plugins behave the same either way.
 */
object IsolatedProjects {

    private const val SWITCH = "org.gradle.unsafe.isolated-projects"

    fun isEnabled(providers: ProviderFactory): Boolean =
        providers.systemProperty(SWITCH).orElse(providers.gradleProperty(SWITCH)).map { it.toBoolean() }.getOrElse(false)
}
