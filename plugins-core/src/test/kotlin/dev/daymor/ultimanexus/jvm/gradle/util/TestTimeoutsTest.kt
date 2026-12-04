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
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

class TestTimeoutsTest {

    private fun resolve(suite: String, vararg properties: kotlin.Pair<String, String>) =
        TestTimeouts.resolve(suite, mapOf(*properties)::get)

    @Nested
    inner class Defaults {

        @ParameterizedTest
        @CsvSource("test,2,15", "integrationTest,5,30", "functionalTest,10,60", "smokeTest,5,30")
        fun `each suite has its default timeouts in minutes`(suite: String, junit: Long, gradle: Long) {
            val resolved = resolve(suite)

            assertThat(resolved.junit).isEqualTo(Duration.ofMinutes(junit))
            assertThat(resolved.gradle).isEqualTo(Duration.ofMinutes(gradle))
        }

        @Test
        fun `performanceTest has no timeout`() {
            val resolved = resolve("performanceTest")

            assertThat(resolved.junit).isNull()
            assertThat(resolved.gradle).isNull()
            assertThat(resolved.junitProperty).isNull()
        }

        @Test
        fun `the junit property is expressed in seconds`() {
            assertThat(resolve("functionalTest").junitProperty).isEqualTo("600s")
        }
    }

    @Nested
    inner class Overrides {

        @Test
        fun `a suite property beats the global property and the default`() {
            val resolved = resolve(
                "integrationTest",
                "test.timeout.junit" to "20m",
                "test.suite.integrationTest.timeout.junit" to "7m",
                "test.suite.integrationTest.timeout.gradle" to "2h",
            )

            assertThat(resolved.junit).isEqualTo(Duration.ofMinutes(7))
            assertThat(resolved.gradle).isEqualTo(Duration.ofHours(2))
        }

        @Test
        fun `the global properties apply to every suite with a default`() {
            val resolved = resolve("functionalTest", "test.timeout.junit" to "30m", "test.timeout.gradle" to "3h")

            assertThat(resolved.junit).isEqualTo(Duration.ofMinutes(30))
            assertThat(resolved.gradle).isEqualTo(Duration.ofHours(3))
        }

        @Test
        fun `the global properties do not switch performanceTest on`() {
            val resolved = resolve("performanceTest", "test.timeout.junit" to "30m", "test.timeout.gradle" to "3h")

            assertThat(resolved.junit).isNull()
            assertThat(resolved.gradle).isNull()
        }

        @Test
        fun `a suite property switches performanceTest on`() {
            val resolved = resolve("performanceTest", "test.suite.performanceTest.timeout.gradle" to "45m")

            assertThat(resolved.gradle).isEqualTo(Duration.ofMinutes(45))
            assertThat(resolved.junit).isNull()
        }

        @ParameterizedTest
        @ValueSource(strings = ["off", "OFF", "none", "false", "0", " 0 "])
        fun `a disabling value switches a net off`(value: String) {
            val resolved = resolve("test", "test.timeout.junit" to value, "test.suite.test.timeout.gradle" to value)

            assertThat(resolved.junit).isNull()
            assertThat(resolved.gradle).isNull()
        }

        @Test
        fun `a suite can re-enable what the global property disabled`() {
            val resolved = resolve("test", "test.timeout.junit" to "off", "test.suite.test.timeout.junit" to "1m")

            assertThat(resolved.junit).isEqualTo(Duration.ofMinutes(1))
        }
    }

    @Nested
    inner class Parsing {

        @ParameterizedTest
        @CsvSource("90s,90", "5m,300", "5,300", "2h,7200", " 3 m ,180")
        fun `parses a number with an optional unit`(value: String, seconds: Long) {
            assertThat(TestTimeouts.parse("k", value)).isEqualTo(Duration.ofSeconds(seconds))
        }

        @ParameterizedTest
        @ValueSource(strings = ["", "abc", "-5m", "1.5m", "5d", "PT5M"])
        fun `rejects an invalid value naming the property`(value: String) {
            assertThatThrownBy { TestTimeouts.parse("test.timeout.junit", value) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("test.timeout.junit")
                .hasMessageContaining("'$value'")
        }
    }
}
