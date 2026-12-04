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

import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Proves that the test plugins put default timeouts on every suite, by reading the configuration of the
 * generated test tasks in a real build.
 */
class TestTimeoutsPluginTest {

    @TempDir
    lateinit var tempDir: File

    /** What a suite's test task is configured with: the JUnit system property and the Gradle timeout. */
    private data class Configured(val junit: String, val gradle: String)

    private fun configuredSuites(vararg properties: Pair<String, String>): Map<String, Configured> {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"timeouts\"")
            .withBuildScript(
                """
                plugins {
                    id("${PluginIds.Test.TEST}")
                    id("${PluginIds.Test.TEST_SUITES}")
                }
                tasks.register("printTimeouts") {
                    doLast {
                        listOf("test", "integrationTest", "functionalTest", "performanceTest").forEach { name ->
                            val task = tasks.named<Test>(name).get()
                            val junit = task.systemProperties["junit.jupiter.execution.timeout.default"]
                            println("TIMEOUTS|${'$'}name|${'$'}junit|${'$'}{task.timeout.orNull}")
                        }
                    }
                }
                """.trimIndent()
            )
        if (properties.isNotEmpty()) fixture.withProperties(*properties)

        return fixture.build("printTimeouts", "-q").output.lines()
            .filter { it.startsWith("TIMEOUTS|") }
            .map { it.split("|") }
            .associate { it[1] to Configured(it[2], it[3]) }
    }

    @Test
    fun `every suite gets its default timeouts and performanceTest none`() {
        val suites = configuredSuites()

        assertThat(suites["test"]).isEqualTo(Configured("120s", "PT15M"))
        assertThat(suites["integrationTest"]).isEqualTo(Configured("300s", "PT30M"))
        assertThat(suites["functionalTest"]).isEqualTo(Configured("600s", "PT1H"))
        assertThat(suites["performanceTest"]).isEqualTo(Configured("null", "null"))
    }

    @Test
    fun `a suite property overrides one suite only`() {
        val suites = configuredSuites(
            "test.suite.functionalTest.timeout.junit" to "20m",
            "test.suite.functionalTest.timeout.gradle" to "2h",
        )

        assertThat(suites["functionalTest"]).isEqualTo(Configured("1200s", "PT2H"))
        assertThat(suites["integrationTest"]).isEqualTo(Configured("300s", "PT30M"))
    }

    @Test
    fun `the global properties change every suite that has a default`() {
        val suites = configuredSuites("test.timeout.junit" to "1m", "test.timeout.gradle" to "10m")

        assertThat(suites["test"]).isEqualTo(Configured("60s", "PT10M"))
        assertThat(suites["integrationTest"]).isEqualTo(Configured("60s", "PT10M"))
        assertThat(suites["functionalTest"]).isEqualTo(Configured("60s", "PT10M"))
        assertThat(suites["performanceTest"]).isEqualTo(Configured("null", "null"))
    }

    @Test
    fun `off disables a net per suite and globally`() {
        val suites = configuredSuites(
            "test.timeout.junit" to "off",
            "test.suite.integrationTest.timeout.gradle" to "0",
        )

        assertThat(suites["test"]).isEqualTo(Configured("null", "PT15M"))
        assertThat(suites["integrationTest"]).isEqualTo(Configured("null", "null"))
        assertThat(suites["functionalTest"]).isEqualTo(Configured("null", "PT1H"))
    }
}
