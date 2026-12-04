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

import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.process.CommandLineArgumentProvider

/**
 * Contributes a single `-Aname=value` annotation-processor option whose value is
 * only known once configuration has finished.
 *
 * Added to a `JavaCompile` task's `options.compilerArgumentProviders`, the value
 * is read at execution time rather than while the script is being evaluated, so
 * a property a later plugin — or the consuming build script — sets is still
 * picked up. The value is an `@Input`, keeping the task correctly out of date
 * when it changes.
 *
 * A named class rather than a lambda: a SAM lambda declared inside a precompiled
 * script plugin closes over the script instance, which the configuration cache
 * cannot serialize.
 */
class ProcessorOptionArgumentProvider(
    private val optionName: String,
    private val optionValue: Provider<String>,
) : CommandLineArgumentProvider {

    @get:Input
    val value: Provider<String> get() = optionValue

    override fun asArguments(): Iterable<String> =
        optionValue.orNull?.takeIf { it.isNotBlank() }
            ?.let { listOf("-A$optionName=$it") }
            ?: emptyList()
}
