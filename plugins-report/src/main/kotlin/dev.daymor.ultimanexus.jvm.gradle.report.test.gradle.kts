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

import dev.daymor.ultimanexus.jvm.gradle.util.ReportUtils.ensureTestSuitesRegistered

/**
 * Plugin for aggregating test reports across multiple test suites.
 * Auto-discovers all registered JvmTestSuites and creates aggregate reports for each.
 *
 * Tasks (auto-generated per discovered suite):
 *   - testAggregateTestReport: Aggregates unit test reports
 *   - (suiteName)AggregateTestReport: Aggregates each discovered suite's reports
 *   - allTestAggregateTestReport: Aggregates all test reports
 *
 * Prerequisites:
 *   - Requires "internal" configuration for project dependencies
 */
plugins {
    java
    `test-report-aggregation`
}

configurations.aggregateTestReportResults {
    extendsFrom(configurations["internal"])
}

val suiteReports = mutableListOf<AggregateTestReport>()

reporting {
    reports {
        val testAggregateTestReport = getByName<AggregateTestReport>("testAggregateTestReport") {
            reportTask { group = "reporting" }
        }
        suiteReports.add(testAggregateTestReport)
    }
}

project.ensureTestSuitesRegistered()

testing.suites.withType<JvmTestSuite>().configureEach {
    val suiteName = name
    if (suiteName != "test" && suiteName != "allTest") {
        val reportName = "${suiteName}AggregateTestReport"
        reporting.reports {
            val report = findByName(reportName) as? AggregateTestReport
                ?: register(reportName, AggregateTestReport::class) {
                    testSuiteName = suiteName
                }.get()
            report.reportTask { group = "reporting" }
            suiteReports.add(report)
        }
    }
}

reporting.reports {
    val allTestAggregateTestReport = findByName("allTestAggregateTestReport")
        as? AggregateTestReport
        ?: register("allTestAggregateTestReport", AggregateTestReport::class) {
            testSuiteName = "allTest"
        }.get()

    allTestAggregateTestReport.reportTask {
        group = "reporting"
        testResults.setFrom(
            provider { suiteReports.map { it.reportTask.get().testResults } }
        )
    }
}
