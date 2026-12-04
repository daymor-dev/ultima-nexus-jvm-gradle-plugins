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

import groovy.json.JsonSlurper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SarifWriterTest {

    private val checkstyle = QualityFinding(
        "Checkstyle", "UnusedImports", QualityFinding.Level.ERROR, "Unused \"import\"\nline two", "src/main/java/A.java", 3, 8,
    )

    private val pmd = QualityFinding("PMD", "UnusedPrivateField", QualityFinding.Level.WARNING, "unused", "src/main/java/My File.java", 5, null)

    private val noLocation = QualityFinding("SpotBugs", "DM_EXIT", QualityFinding.Level.WARNING, "exit", null, null, null)

    @Suppress("UNCHECKED_CAST")
    private fun parse(findings: List<QualityFinding>, tools: List<String>): Map<String, Any?> =
        JsonSlurper().parseText(SarifWriter.write(findings, tools)) as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.runs(): List<Map<String, Any?>> = this["runs"] as List<Map<String, Any?>>

    @Test
    fun `writes valid SARIF 2_1_0 with one run per tool`() {
        val sarif = parse(listOf(checkstyle, pmd, noLocation), listOf("Checkstyle", "PMD", "SpotBugs"))

        assertThat(sarif["version"]).isEqualTo("2.1.0")
        assertThat(sarif.runs()).hasSize(3)
        @Suppress("UNCHECKED_CAST")
        val names = sarif.runs().map { ((it["tool"] as Map<String, Any?>)["driver"] as Map<String, Any?>)["name"] }
        assertThat(names).containsExactly("Checkstyle", "PMD", "SpotBugs")
    }

    @Test
    fun `escapes quotes and newlines and keeps the location`() {
        val run = parse(listOf(checkstyle), listOf("Checkstyle")).runs().single()

        @Suppress("UNCHECKED_CAST")
        val result = (run["results"] as List<Map<String, Any?>>).single()
        assertThat(result["ruleId"]).isEqualTo("UnusedImports")
        assertThat(result["level"]).isEqualTo("error")
        @Suppress("UNCHECKED_CAST")
        assertThat((result["message"] as Map<String, Any?>)["text"]).isEqualTo("Unused \"import\"\nline two")
        assertThat(SarifWriter.write(listOf(checkstyle), listOf("Checkstyle")))
            .contains("\"startLine\": 3, \"startColumn\": 8")
    }

    @Test
    fun `encodes spaces in the location uri and omits locations when there is no file`() {
        val text = SarifWriter.write(listOf(pmd, noLocation), listOf("PMD", "SpotBugs"))

        assertThat(text).contains("src/main/java/My%20File.java")
        assertThat(text).doesNotContain("startColumn\": null")
        val spotBugs = parse(listOf(noLocation), listOf("SpotBugs")).runs().single()
        @Suppress("UNCHECKED_CAST")
        assertThat((spotBugs["results"] as List<Map<String, Any?>>).single()).doesNotContainKey("locations")
    }

    @Test
    fun `a tool without findings still has a run with empty results`() {
        val run = parse(emptyList(), listOf("PMD")).runs().single()

        assertThat(run["results"] as List<*>).isEmpty()
    }

    @Test
    fun `quotes control characters`() {
        assertThat(SarifWriter.quote("a\u0001\t\\")).isEqualTo("\"a\\u0001\\t\\\\\"")
    }
}
