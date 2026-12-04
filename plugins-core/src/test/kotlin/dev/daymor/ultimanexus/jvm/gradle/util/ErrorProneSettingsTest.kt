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

import dev.daymor.ultimanexus.jvm.gradle.util.ErrorProneSettings.Severity
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ErrorProneSettingsTest {

    @Nested
    inner class Severities {

        @ParameterizedTest
        @CsvSource("off,OFF", "warn,WARN", "error,ERROR", "ERROR,ERROR", " Warn ,WARN")
        fun `a severity is off, warn or error in any case`(text: String, expected: Severity) {
            assertThat(ErrorProneSettings.parseSeverity("errorprone.nullaway.severity", text)).isEqualTo(expected)
        }

        @ParameterizedTest
        @ValueSource(strings = ["", "true", "warning", "fatal"])
        fun `any other value names the property and the allowed values`(text: String) {
            assertThatThrownBy { ErrorProneSettings.parseSeverity("errorprone.nullaway.severity", text) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("errorprone.nullaway.severity")
                .hasMessageContaining("off, warn or error")
        }
    }

    @Nested
    inner class NullAwayScope {

        @Test
        fun `annotated packages become the option, with generated code left out`() {
            val options = ErrorProneSettings.nullAwayOptions(
                Severity.ERROR, listOf("dev.example", "dev.other"), onlyNullMarked = false, jspecifyMode = false,
            )

            assertThat(options).containsExactlyInAnyOrderEntriesOf(
                mapOf(
                    "NullAway:AnnotatedPackages" to "dev.example,dev.other",
                    "NullAway:TreatGeneratedAsUnannotated" to "true",
                ),
            )
        }

        @Test
        fun `only-null-marked replaces the packages and jspecify mode is passed on`() {
            val options = ErrorProneSettings.nullAwayOptions(
                Severity.WARN, emptyList(), onlyNullMarked = true, jspecifyMode = true,
            )

            assertThat(options).containsExactlyInAnyOrderEntriesOf(
                mapOf(
                    "NullAway:OnlyNullMarked" to "true",
                    "NullAway:JSpecifyMode" to "true",
                    "NullAway:TreatGeneratedAsUnannotated" to "true",
                ),
            )
        }

        @Test
        fun `a switched-off NullAway needs no scope and yields no options`() {
            assertThat(ErrorProneSettings.nullAwayOptions(Severity.OFF, emptyList(), false, false)).isEmpty()
        }

        @Test
        fun `NullAway without a scope fails with the properties to set`() {
            assertThatThrownBy { ErrorProneSettings.nullAwayOptions(Severity.ERROR, emptyList(), false, false) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("errorprone.nullaway.annotatedPackages")
                .hasMessageContaining("errorprone.nullaway.onlyNullMarked")
                .hasMessageContaining("errorprone.nullaway.severity=off")
        }

        @Test
        fun `both scopes together fail because NullAway accepts exactly one`() {
            assertThatThrownBy { ErrorProneSettings.nullAwayOptions(Severity.ERROR, listOf("a"), true, false) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("exactly one")
        }
    }

    @Nested
    inner class WerrorPolicy {

        @ParameterizedTest
        @CsvSource(
            "OFF,OFF,true",
            "ERROR,OFF,true",
            "ERROR,ERROR,true",
            "OFF,ERROR,true",
            "WARN,OFF,false",
            "OFF,WARN,false",
            "WARN,ERROR,false",
        )
        fun `-Werror stays unless a check is reported as a warning`(nullAway: Severity, builtin: Severity, keeps: Boolean) {
            assertThat(ErrorProneSettings.keepsWerror(nullAway, builtin)).isEqualTo(keeps)
        }
    }

    @Nested
    inner class CompilerJdk {

        @Test
        fun `a compiler older than JDK 21 is refused with the version Error Prone needs`() {
            assertThatThrownBy { ErrorProneSettings.requireCompilerJdk(17) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("JDK 21")
                .hasMessageContaining("jdkVersion=17")
        }

        @ParameterizedTest
        @ValueSource(ints = [21, 25])
        fun `JDK 21 and later are accepted`(jdk: Int) {
            ErrorProneSettings.requireCompilerJdk(jdk)
        }

        @ParameterizedTest
        @CsvSource("21,true", "22,false", "25,false")
        fun `JSpecify mode needs the type annotation flag below JDK 22`(jdk: Int, needsFlag: Boolean) {
            assertThat(ErrorProneSettings.needsTypeAnnotationsFlag(jdk)).isEqualTo(needsFlag)
        }
    }

    @Test
    fun `generated sources are excluded by path by default`() {
        val excluded = Regex(ErrorProneSettings.DEFAULT_EXCLUDED_PATHS)

        assertThat(excluded.containsMatchIn("/w/app/build/generated/sources/annotationProcessor/java/main/A.java")).isTrue()
        assertThat(excluded.containsMatchIn("/w/app/src/main/java/example/A.java")).isFalse()
    }
}
