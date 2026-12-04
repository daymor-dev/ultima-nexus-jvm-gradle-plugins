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

package dev.daymor.ultimanexus.jvm.gradle.spotless

import com.diffplug.spotless.FormatterStep
import com.diffplug.spotless.ThrowingEx
import com.diffplug.spotless.generic.LicenseHeaderStep

/**
 * A Spotless licence-header step whose header text is produced only when the step first formats a file.
 *
 * The header of a project that does not set its own comes out of the quality-config artifact, which is
 * resolved through a Gradle configuration. Resolving a configuration while the build is configured is
 * a build performance and scalability issue Gradle reports on every run, so the text must not be read
 * while the `spotless` block is evaluated: [create] takes a function and Spotless calls it when it
 * computes the step's state for a formatting or up-to-date check, at execution time.
 */
object LazyLicenseHeaderStep {

    /**
     * The step prefixing every formatted file with [header], placed before the first line matching [delimiter].
     */
    fun create(delimiter: String, header: () -> String): FormatterStep =
        LicenseHeaderStep.headerDelimiter(ThrowingEx.Supplier { header() }, delimiter).build()
}
