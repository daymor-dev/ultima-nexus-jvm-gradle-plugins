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

import org.gradle.api.Task
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec

/**
 * Lets a task run only while a boolean property is `true`, reading the
 * property when the task is about to execute rather than when it is
 * configured.
 *
 * A named class rather than a lambda: a SAM lambda declared inside a
 * precompiled script plugin closes over the script instance, which the
 * configuration cache cannot serialize.
 */
class EnabledWhen(private val flag: Provider<Boolean>) : Spec<Task> {

    override fun isSatisfiedBy(element: Task): Boolean = flag.getOrElse(false)
}
