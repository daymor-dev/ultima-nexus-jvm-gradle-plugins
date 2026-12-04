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

/** The plain-text summary of a quality run: counts per tool, then every finding on one line. */
object QualitySummary {

    fun render(findings: List<QualityFinding>, tools: List<String>): String {

        val builder = StringBuilder()
        tools.forEach { tool ->
            builder.append(tool).append(": ").append(findings.count { it.tool == tool }).append(" finding(s)\n")
        }
        builder.append("Total: ").append(findings.size).append("\n")
        if (findings.isNotEmpty()) {
            builder.append("\n")
            findings.forEach { f ->
                val where = listOfNotNull(f.file, f.line?.toString()).joinToString(":").ifEmpty { "-" }
                builder.append("$where [${f.tool}/${f.ruleId}] ${f.message}\n")
            }
        }
        return builder.toString()
    }
}
