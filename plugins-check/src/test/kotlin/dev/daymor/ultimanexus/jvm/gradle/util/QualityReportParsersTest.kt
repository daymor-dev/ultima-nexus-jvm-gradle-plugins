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
import org.junit.jupiter.api.Test

class QualityReportParsersTest {

    @Test
    fun `parses Checkstyle errors with file, position, rule and severity`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <checkstyle version="10.0">
              <file name="/p/src/main/java/A.java">
                <error line="3" column="8" severity="error" message="Unused import - java.util.List." source="com.puppycrawl.tools.checkstyle.checks.imports.UnusedImportsCheck"/>
                <error line="9" severity="info" message="note" source="com.puppycrawl.tools.checkstyle.checks.Foo"/>
              </file>
              <file name="/p/src/main/java/B.java"/>
            </checkstyle>
        """.trimIndent()

        val findings = QualityReportParsers.checkstyle(xml)

        assertThat(findings).hasSize(2)
        assertThat(findings[0]).isEqualTo(
            QualityFinding("Checkstyle", "UnusedImports", QualityFinding.Level.ERROR, "Unused import - java.util.List.", "/p/src/main/java/A.java", 3, 8),
        )
        assertThat(findings[1].level).isEqualTo(QualityFinding.Level.NOTE)
        assertThat(findings[1].blocking).isFalse()
        assertThat(findings[1].column).isNull()
    }

    @Test
    fun `parses PMD violations and processing errors`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <pmd version="7.0.0" timestamp="2026-01-01T00:00:00.000">
              <file name="/p/src/main/java/A.java">
                <violation beginline="5" endline="5" begincolumn="9" endcolumn="12" rule="UnusedPrivateField" ruleset="Best Practices" priority="3">
                  Avoid unused private fields such as 'x'.
                </violation>
              </file>
              <error filename="/p/src/main/java/Bad.java" msg="ParseException"/>
            </pmd>
        """.trimIndent()

        val findings = QualityReportParsers.pmd(xml)

        assertThat(findings).hasSize(2)
        assertThat(findings[0].ruleId).isEqualTo("UnusedPrivateField")
        assertThat(findings[0].message).isEqualTo("Avoid unused private fields such as 'x'.")
        assertThat(findings[0].line).isEqualTo(5)
        assertThat(findings[0].column).isEqualTo(9)
        assertThat(findings[0].level).isEqualTo(QualityFinding.Level.WARNING)
        assertThat(findings[1].ruleId).isEqualTo("ProcessingError")
        assertThat(findings[1].level).isEqualTo(QualityFinding.Level.ERROR)
        assertThat(findings[1].file).isEqualTo("/p/src/main/java/Bad.java")
    }

    @Test
    fun `parses SpotBugs instances using their own source line`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <BugCollection version="4.8.0">
              <BugInstance type="NP_NULL_ON_SOME_PATH" priority="1" category="CORRECTNESS">
                <ShortMessage>Possible null pointer dereference</ShortMessage>
                <LongMessage>Possible null pointer dereference in example.A.run()</LongMessage>
                <Class classname="example.A">
                  <SourceLine classname="example.A" start="1" end="20" sourcepath="example/Other.java"/>
                </Class>
                <SourceLine classname="example.A" start="12" end="12" sourcepath="example/A.java" primary="true"/>
              </BugInstance>
              <BugInstance type="DM_EXIT" priority="2" category="BAD_PRACTICE">
                <ShortMessage>Method invokes System.exit</ShortMessage>
              </BugInstance>
            </BugCollection>
        """.trimIndent()

        val findings = QualityReportParsers.spotBugs(xml)

        assertThat(findings).hasSize(2)
        assertThat(findings[0]).isEqualTo(
            QualityFinding("SpotBugs", "NP_NULL_ON_SOME_PATH", QualityFinding.Level.ERROR, "Possible null pointer dereference in example.A.run()", "example/A.java", 12, null),
        )
        assertThat(findings[1].message).isEqualTo("Method invokes System.exit")
        assertThat(findings[1].file).isNull()
        assertThat(findings[1].level).isEqualTo(QualityFinding.Level.WARNING)
    }

    @Test
    fun `an empty report has no findings`() {
        assertThat(QualityReportParsers.checkstyle("<checkstyle version=\"10\"/>")).isEmpty()
        assertThat(QualityReportParsers.pmd("<pmd version=\"7\"/>")).isEmpty()
        assertThat(QualityReportParsers.spotBugs("<BugCollection/>")).isEmpty()
    }

    @Test
    fun `refuses a DOCTYPE declaration`() {
        val xml = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><checkstyle>&e;</checkstyle>"

        assertThatThrownBy { QualityReportParsers.checkstyle(xml) }.isInstanceOf(Exception::class.java)
    }
}
