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

/**
 * The project filter of the quality export: the value of `qualityExport.projects`, a comma separated list of
 * project paths such as `:a,:b:c`. A blank or missing value selects every project.
 */
object QualityExportFilter {

    /** The selected project paths, or null when every project is selected. */
    fun parse(value: String?): Set<String>? {
        val paths = value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { if (it.startsWith(":")) it else ":$it" }
        return if (paths.isEmpty()) null else paths.toSet()
    }

    fun includes(filter: Set<String>?, projectPath: String): Boolean = filter == null || projectPath in filter
}
