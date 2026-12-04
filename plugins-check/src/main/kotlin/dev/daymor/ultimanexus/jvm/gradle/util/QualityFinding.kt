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

/** One finding of a quality tool, in the shape the summary and the SARIF writer share. */
data class QualityFinding(
    val tool: String,
    val ruleId: String,
    val level: Level,
    val message: String,
    val file: String?,
    val line: Int?,
    val column: Int?,
) {

    /** Notes (Checkstyle `info`) are listed but do not fail the build, as the tools themselves do not fail on them. */
    val blocking: Boolean get() = level != Level.NOTE

    enum class Level(val sarif: String) { ERROR("error"), WARNING("warning"), NOTE("note") }
}
