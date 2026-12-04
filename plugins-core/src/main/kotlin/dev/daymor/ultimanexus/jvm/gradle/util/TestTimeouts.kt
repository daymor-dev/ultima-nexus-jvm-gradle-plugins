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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import org.gradle.api.tasks.testing.Test
import java.time.Duration

/**
 * Default timeouts of a test suite, so that a hung test fails instead of blocking a build forever.
 *
 * Two nets per suite:
 * - a JUnit Jupiter timeout (`junit.jupiter.execution.timeout.default`) that fails the single test, or the
 *   `@BeforeAll` that boots a context, with a clear message while the rest of the suite carries on;
 * - a Gradle `Test.timeout` that interrupts the whole task when even that did not help (a hang outside
 *   JUnit's reach, a deadlocked JVM, a blocked shutdown).
 *
 * Resolution order for each net: the suite's own property (`test.suite.<name>.timeout.junit` /
 * `.timeout.gradle`), then the global one (`test.timeout.junit` / `test.timeout.gradle`), then the suite's
 * default. A suite whose default is "off" (`performanceTest`: benchmarks are long by nature) ignores the
 * global property and only follows its own. The values `off`, `none`, `false` and `0` disable a net.
 *
 * A value is a positive whole number with an optional unit: `90s`, `5m`, `2h`; without a unit it counts minutes.
 */
object TestTimeouts {

    /** Resolved timeouts of one suite; a null duration means no timeout. */
    data class Resolved(val junit: Duration?, val gradle: Duration?) {
        /** The value of the JUnit property, in a unit JUnit accepts, or null when disabled. */
        val junitProperty: String? get() = junit?.let { "${it.seconds}s" }
    }

    private data class Limits(val junit: Duration?, val gradle: Duration?)

    private val UNIT_SUITE = Limits(Duration.ofMinutes(2), Duration.ofMinutes(15))
    private val INTEGRATION = Limits(Duration.ofMinutes(5), Duration.ofMinutes(30))
    private val FUNCTIONAL = Limits(Duration.ofMinutes(10), Duration.ofMinutes(60))
    private val OFF = Limits(null, null)

    private val DISABLED = setOf("off", "none", "false", "0")

    /** The unit-test suite of the `java` plugin. */
    const val UNIT_SUITE_NAME = "test"

    /**
     * The default of a suite. Suites without a dedicated default (custom suites such as `smokeTest`) get the
     * integration values: they are not unit tests, and a stranger's custom suite should still not hang forever.
     */
    fun defaultsFor(suiteName: String): Resolved {
        val defaults = when (suiteName) {
            UNIT_SUITE_NAME -> UNIT_SUITE
            "functionalTest" -> FUNCTIONAL
            "performanceTest" -> OFF
            else -> INTEGRATION
        }
        return Resolved(defaults.junit, defaults.gradle)
    }

    /**
     * Resolves the timeouts of [suiteName].
     *
     * @param lookup reads a Gradle property by key (null when unset)
     * @throws IllegalArgumentException with the property key when a value is not a valid timeout
     */
    fun resolve(suiteName: String, lookup: (String) -> String?): Resolved {
        val defaults = defaultsFor(suiteName)
        return Resolved(
            junit = pick(
                key = "${PropertyKeys.Test.SUITE_PREFIX}$suiteName.${PropertyKeys.Test.SUITE_TIMEOUT_JUNIT}",
                globalKey = PropertyKeys.Test.TIMEOUT_JUNIT,
                default = defaults.junit,
                lookup = lookup,
            ),
            gradle = pick(
                key = "${PropertyKeys.Test.SUITE_PREFIX}$suiteName.${PropertyKeys.Test.SUITE_TIMEOUT_GRADLE}",
                globalKey = PropertyKeys.Test.TIMEOUT_GRADLE,
                default = defaults.gradle,
                lookup = lookup,
            ),
        )
    }

    /**
     * Applies [resolved] to [task]: the JUnit property as a system property and the Gradle timeout. A disabled
     * net leaves the task untouched, so a value the build set itself stays in force.
     */
    fun apply(task: Test, resolved: Resolved) {
        resolved.junitProperty?.let { task.systemProperty(Defaults.JUNIT_TIMEOUT_SYSTEM_PROPERTY, it) }
        resolved.gradle?.let { task.timeout.set(it) }
    }

    private fun pick(key: String, globalKey: String, default: Duration?, lookup: (String) -> String?): Duration? {
        lookup(key)?.let { return parse(key, it) }
        if (default == null) return null
        lookup(globalKey)?.let { return parse(globalKey, it) }
        return default
    }

    /** Parses [value] of the property [key]; null means disabled. */
    fun parse(key: String, value: String): Duration? {
        val text = value.trim().lowercase()
        if (text in DISABLED) return null
        val match = Regex("""(\d+)\s*([smh]?)""").matchEntire(text)
            ?: throw invalid(key, value)
        val amount = match.groupValues[1].toLong()
        if (amount == 0L) return null
        return when (match.groupValues[2]) {
            "s" -> Duration.ofSeconds(amount)
            "h" -> Duration.ofHours(amount)
            else -> Duration.ofMinutes(amount)
        }
    }

    private fun invalid(key: String, value: String) = IllegalArgumentException(
        "Invalid value '$value' for '$key': use a whole number with an optional unit (90s, 5m, 2h; minutes by " +
            "default) or off/0 to disable the timeout"
    )
}
