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
 * Minimal, dependency-free JSON writer for the quality tools export.
 *
 * Supports exactly the value kinds the export needs: maps (insertion order is kept), iterables, strings,
 * numbers, booleans and null. Output is pretty-printed with two-space indentation and is deterministic, so an
 * unchanged build writes a byte-identical file.
 */
object QualityToolsJson {

    /** Version of the export schema; bumped on every incompatible change of key names or meaning. */
    const val SCHEMA_VERSION = 1

    /** Identifier written into the `generator` key so a reader can tell where the file came from. */
    const val GENERATOR = "dev.daymor.ultimanexus.jvm.gradle.check.quality-export"

    fun render(value: Any?): String = StringBuilder().also { write(it, value, 0) }.append('\n').toString()

    /**
     * Wraps already rendered per-project JSON documents into the top-level export document.
     * The fragments are embedded verbatim, re-indented below the `projects` key.
     */
    fun aggregate(rootDir: String, projectFragments: List<String>): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"schemaVersion\": ").append(SCHEMA_VERSION).append(",\n")
        sb.append("  \"generator\": ").append(quote(GENERATOR)).append(",\n")
        sb.append("  \"rootDir\": ").append(quote(rootDir)).append(",\n")
        sb.append("  \"projects\": [")
        projectFragments.forEachIndexed { index, fragment ->
            sb.append(if (index == 0) "\n" else ",\n")
            fragment.trim().lines().forEach { line -> sb.append("    ").append(line).append('\n') }
            sb.setLength(sb.length - 1)
        }
        sb.append(if (projectFragments.isEmpty()) "]\n" else "\n  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun quote(text: String): String {
        val sb = StringBuilder(text.length + 2)
        sb.append('"')
        for (ch in text) {
            when {
                ch == '"' -> sb.append("\\\"")
                ch == '\\' -> sb.append("\\\\")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch < ' ' -> sb.append(String.format("\\u%04x", ch.code))
                else -> sb.append(ch)
            }
        }
        return sb.append('"').toString()
    }

    private fun write(sb: StringBuilder, value: Any?, depth: Int) {
        when (value) {
            null -> sb.append("null")
            is String -> sb.append(quote(value))
            is Boolean, is Int, is Long -> sb.append(value.toString())
            is Number -> sb.append(value.toString())
            is Map<*, *> -> writeObject(sb, value, depth)
            is Iterable<*> -> writeArray(sb, value.toList(), depth)
            is Array<*> -> writeArray(sb, value.toList(), depth)
            else -> sb.append(quote(value.toString()))
        }
    }

    private fun writeObject(sb: StringBuilder, map: Map<*, *>, depth: Int) {
        if (map.isEmpty()) {
            sb.append("{}")
            return
        }
        sb.append("{\n")
        var first = true
        for ((key, v) in map) {
            if (!first) sb.append(",\n")
            first = false
            sb.append(INDENT.repeat(depth + 1)).append(quote(key.toString())).append(": ")
            write(sb, v, depth + 1)
        }
        sb.append('\n').append(INDENT.repeat(depth)).append('}')
    }

    private fun writeArray(sb: StringBuilder, items: List<*>, depth: Int) {
        if (items.isEmpty()) {
            sb.append("[]")
            return
        }
        sb.append("[\n")
        items.forEachIndexed { index, item ->
            if (index > 0) sb.append(",\n")
            sb.append(INDENT.repeat(depth + 1))
            write(sb, item, depth + 1)
        }
        sb.append('\n').append(INDENT.repeat(depth)).append(']')
    }

    private const val INDENT = "  "
}
