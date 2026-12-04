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
 * Writes one SARIF 2.1.0 log with a run per tool. Written by hand because the format needs only a handful of
 * fields and the plugin has no JSON library on its classpath.
 */
object SarifWriter {

    private const val SCHEMA = "https://json.schemastore.org/sarif-2.1.0.json"

    fun write(findings: List<QualityFinding>, tools: List<String>): String {

        val runs = tools.joinToString(",\n") { tool -> run(tool, findings.filter { it.tool == tool }) }
        return """{
  "${'$'}schema": "$SCHEMA",
  "version": "2.1.0",
  "runs": [
$runs
  ]
}
"""
    }

    private fun run(tool: String, findings: List<QualityFinding>): String {

        val rules = findings.map { it.ruleId }.distinct().sorted()
            .joinToString(",") { """{"id": ${quote(it)}}""" }
        val results = findings.joinToString(",\n") { result(it) }
        return """    {
      "tool": {"driver": {"name": ${quote(tool)}, "rules": [$rules]}},
      "results": [
$results
      ]
    }"""
    }

    private fun result(finding: QualityFinding): String {

        val region = finding.line?.let { line ->
            val column = finding.column?.let { """, "startColumn": $it""" } ?: ""
            """, "region": {"startLine": $line$column}"""
        } ?: ""
        val locations = finding.file?.let { file ->
            """,
          "locations": [{"physicalLocation": {"artifactLocation": {"uri": ${quote(uri(file))}}$region}}]"""
        } ?: ""
        return """        {
          "ruleId": ${quote(finding.ruleId)},
          "level": "${finding.level.sarif}",
          "message": {"text": ${quote(finding.message)}}$locations
        }"""
    }

    private fun uri(path: String): String = path.replace('\\', '/').replace(" ", "%20")

    /** A JSON string literal, escaping quotes, backslashes and control characters. */
    fun quote(text: String): String {

        val out = StringBuilder("\"")
        for (c in text) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u%04x".format(c.code))
                else -> out.append(c)
            }
        }
        return out.append('"').toString()
    }
}
