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

import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

/**
 * Build-wide slots for test tasks that boot an application context.
 *
 * A context-booting suite forks a JVM with a large heap and usually a database container. Gradle's
 * `--max-workers` also bounds compilation and every other task, so lowering it to protect memory slows the
 * whole build. Registered with `maxParallelUsages`, this service bounds only those test tasks: many
 * projects' suites can then be requested in one invocation, which configures the build once, while at
 * most that many of their JVMs run at the same time.
 */
abstract class ContextBootingTestSlots : BuildService<BuildServiceParameters.None>
