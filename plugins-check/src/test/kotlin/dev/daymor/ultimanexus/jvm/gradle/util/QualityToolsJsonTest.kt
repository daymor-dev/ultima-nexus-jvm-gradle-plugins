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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class QualityToolsJsonTest {

    @Test
    fun `renders nested maps and lists in insertion order with two-space indentation`() {
        val json = QualityToolsJson.render(linkedMapOf("b" to 1, "a" to listOf("x", "y"), "c" to linkedMapOf("k" to true)))

        assertThat(json).isEqualTo(
            """
            {
              "b": 1,
              "a": [
                "x",
                "y"
              ],
              "c": {
                "k": true
              }
            }

            """.trimIndent()
        )
    }

    @Test
    fun `renders empty collections and null compactly`() {
        val json = QualityToolsJson.render(linkedMapOf("l" to emptyList<String>(), "m" to emptyMap<String, String>(), "n" to null))

        assertThat(json).contains("\"l\": []").contains("\"m\": {}").contains("\"n\": null")
    }

    @Test
    fun `escapes quotes backslashes and control characters`() {
        assertThat(QualityToolsJson.quote("a\"b\\c\nd\te\u0001")).isEqualTo("\"a\\\"b\\\\c\\nd\\te\\u0001\"")
    }

    @Test
    fun `aggregate wraps fragments below projects with the schema version`() {
        val fragment = QualityToolsJson.render(linkedMapOf("path" to ":a"))

        val json = QualityToolsJson.aggregate("/root", listOf(fragment, fragment))

        assertThat(json).startsWith("{\n  \"schemaVersion\": 1,\n")
        assertThat(json).contains("\"generator\": \"" + QualityToolsJson.GENERATOR + "\"")
        assertThat(json).contains("\"rootDir\": \"/root\"")
        assertThat(json).contains("  \"projects\": [\n    {\n      \"path\": \":a\"\n    },\n    {\n      \"path\": \":a\"\n    }\n  ]\n")
    }

    @Test
    fun `aggregate of no projects is an empty array`() {
        assertThat(QualityToolsJson.aggregate("/root", emptyList())).contains("\"projects\": []")
    }
}
