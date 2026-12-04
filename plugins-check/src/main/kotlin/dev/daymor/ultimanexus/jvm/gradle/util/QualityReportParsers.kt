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

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource

/**
 * Parses the XML reports of Checkstyle, PMD and SpotBugs into [QualityFinding]s. Parsing refuses DOCTYPE
 * declarations and external entities: a report is build output, not trusted input.
 */
object QualityReportParsers {

    const val CHECKSTYLE = "Checkstyle"
    const val PMD = "PMD"
    const val SPOTBUGS = "SpotBugs"

    private fun parse(xml: String): Element {

        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
    }

    private fun Element.children(name: String): List<Element> =
        (0 until childNodes.length)
            .map { childNodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == name }
            .map { it as Element }

    private fun Element.intOrNull(name: String): Int? = getAttribute(name).toIntOrNull()

    private fun checkstyleLevel(severity: String): QualityFinding.Level =
        when (severity.lowercase()) {
            "error" -> QualityFinding.Level.ERROR
            "warning" -> QualityFinding.Level.WARNING
            else -> QualityFinding.Level.NOTE
        }

    /** Checkstyle XML: `file/error` elements. An `info` severity is a note, not a violation of the build. */
    fun checkstyle(xml: String): List<QualityFinding> =
        parse(xml).children("file").flatMap { file ->
            file.children("error").map { error ->
                QualityFinding(
                    tool = CHECKSTYLE,
                    ruleId = error.getAttribute("source").substringAfterLast('.').removeSuffix("Check"),
                    level = checkstyleLevel(error.getAttribute("severity")),
                    message = error.getAttribute("message"),
                    file = file.getAttribute("name").ifEmpty { null },
                    line = error.intOrNull("line"),
                    column = error.intOrNull("column"),
                )
            }
        }

    /** PMD XML: `file/violation` elements plus `error` entries for files PMD could not process. */
    fun pmd(xml: String): List<QualityFinding> {

        val root = parse(xml)
        val violations = root.children("file").flatMap { file ->
            file.children("violation").map { violation ->
                QualityFinding(
                    tool = PMD,
                    ruleId = violation.getAttribute("rule"),
                    level = if (violation.getAttribute("priority").toIntOrNull()?.let { it <= 2 } == true) {
                        QualityFinding.Level.ERROR
                    } else {
                        QualityFinding.Level.WARNING
                    },
                    message = violation.textContent.trim(),
                    file = file.getAttribute("name").ifEmpty { null },
                    line = violation.intOrNull("beginline"),
                    column = violation.intOrNull("begincolumn"),
                )
            }
        }
        val errors = root.children("error").map { error ->
            QualityFinding(
                tool = PMD,
                ruleId = "ProcessingError",
                level = QualityFinding.Level.ERROR,
                message = error.getAttribute("msg"),
                file = error.getAttribute("filename").ifEmpty { null },
                line = null,
                column = null,
            )
        }
        return violations + errors
    }

    /** SpotBugs XML: `BugInstance` elements; the location is the instance's own (not a nested) `SourceLine`. */
    fun spotBugs(xml: String): List<QualityFinding> =
        parse(xml).children("BugInstance").map { bug ->
            val sourceLine = bug.children("SourceLine").let { lines ->
                lines.firstOrNull { it.getAttribute("primary") == "true" } ?: lines.firstOrNull()
            }
            QualityFinding(
                tool = SPOTBUGS,
                ruleId = bug.getAttribute("type"),
                level = if (bug.getAttribute("priority") == "1") QualityFinding.Level.ERROR else QualityFinding.Level.WARNING,
                message = bug.children("LongMessage").firstOrNull()?.textContent?.trim()
                    ?: bug.children("ShortMessage").firstOrNull()?.textContent?.trim()
                    ?: bug.getAttribute("type"),
                file = sourceLine?.getAttribute("sourcepath")?.ifEmpty { null },
                line = sourceLine?.intOrNull("start"),
                column = null,
            )
        }
}
