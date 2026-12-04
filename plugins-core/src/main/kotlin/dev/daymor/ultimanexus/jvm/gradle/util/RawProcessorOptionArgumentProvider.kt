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
import org.gradle.api.tasks.Optional
import org.gradle.process.CommandLineArgumentProvider

/**
 * Contributes one `-A` annotation-processor option given as a complete
 * `name=value` string, read when the compiler runs.
 *
 * Reading at execution time means a value the consuming build script sets
 * after the plugin was applied is still honoured. The option is an `@Input`,
 * so changing it makes the task out of date. An absent or blank option
 * contributes nothing.
 *
 * A named class rather than a lambda: a SAM lambda declared inside a
 * precompiled script plugin closes over the script instance, which the
 * configuration cache cannot serialize.
 */
class RawProcessorOptionArgumentProvider(
    private val option: Provider<String>,
) : CommandLineArgumentProvider {

    @get:Input
    @get:Optional
    val value: Provider<String> get() = option

    override fun asArguments(): Iterable<String> =
        option.orNull?.takeIf { it.isNotBlank() }
            ?.let { listOf("-A$it") }
            ?: emptyList()
}
