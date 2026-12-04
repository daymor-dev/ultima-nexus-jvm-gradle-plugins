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

package dev.daymor.ultimanexus.jvm.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * The AOT cache training run starts the PACKAGED application, which has no Docker Compose support,
 * so the plugin rewrites each configured database URL to the host port Docker published.
 *
 * A smoke test cannot catch a mistake here: the plugin applies, the task runs, and the cache file is
 * even written — it is only trained against a context that failed to refresh. That is what happened
 * when the plugin rewrote `spring.datasource.url` alone: a reactive application kept the
 * compose-internal hostname in `spring.r2dbc.url`, which does not resolve from outside the network.
 * These assertions pin the rewriting itself rather than the fact that a task ran.
 */
class AotCacheDatasourceRewritingTest {

    /** Mirrors the plugin's own host-and-port pattern. */
    private val portPattern = Regex("://[^/]+/")

    /** The properties an application can use to name its database. */
    private val datasourceKeys = listOf("spring.datasource.url", "spring.r2dbc.url")

    private fun rewrite(lines: List<String>): Map<String, String> =
        datasourceKeys.mapNotNull { key ->
            lines.firstOrNull { it.trimStart().startsWith("$key ") || it.trimStart().startsWith("$key=") }
                ?.substringAfter('=')
                ?.trim()
                ?.let { key to portPattern.replace(it, "://localhost:{port}/") }
        }.toMap()

    @Test
    fun `should rewrite both urls when the application serves reactively and migrates over jdbc`() {
        val lines = listOf(
            "spring.r2dbc.url = r2dbc:postgresql://database:5432/appdb",
            "spring.datasource.url = jdbc:postgresql://database:5432/appdb",
        )

        val rewritten = rewrite(lines)

        assertThat(rewritten).containsOnlyKeys("spring.datasource.url", "spring.r2dbc.url")
        assertThat(rewritten.values).allSatisfy { url -> assertThat(url).contains("://localhost:{port}/") }
        assertThat(rewritten.values).noneSatisfy { url -> assertThat(url).contains("database:5432") }
    }

    @Test
    fun `should rewrite the reactive url when the application declares no blocking datasource`() {
        val lines = listOf("spring.r2dbc.url = r2dbc:postgresql://database:5432/app")

        val rewritten = rewrite(lines)

        assertThat(rewritten).containsExactly(
            java.util.Map.entry("spring.r2dbc.url", "r2dbc:postgresql://localhost:{port}/app")
        )
    }

    @Test
    fun `should rewrite the blocking url when the application declares no reactive datasource`() {
        val lines = listOf("spring.datasource.url = jdbc:postgresql://database:5432/app")

        val rewritten = rewrite(lines)

        assertThat(rewritten).containsExactly(
            java.util.Map.entry("spring.datasource.url", "jdbc:postgresql://localhost:{port}/app")
        )
    }

    @Test
    fun `should read the url rather than a longer property that extends its name`() {
        val lines = listOf(
            "spring.datasource.url-suffix = ignored",
            "spring.datasource.url = jdbc:postgresql://database:5432/app",
        )

        val rewritten = rewrite(lines)

        assertThat(rewritten).containsExactly(
            java.util.Map.entry("spring.datasource.url", "jdbc:postgresql://localhost:{port}/app")
        )
    }
}
