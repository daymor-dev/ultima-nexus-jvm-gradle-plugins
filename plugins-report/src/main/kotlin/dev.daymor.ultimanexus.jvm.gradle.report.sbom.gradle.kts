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

/**
 * Plugin for generating Software Bill of Materials (SBOM) using CycloneDX.
 * Configures SBOM generation in JSON format for runtime dependencies.
 *
 * Tasks:
 *   - cyclonedxBom: Generates SBOM in JSON format
 *   - cyclonedxDirectBom: Generates direct dependencies SBOM
 *
 * Output:
 *   - build/reports/sbom/bom.json
 */
import dev.daymor.ultimanexus.jvm.gradle.util.IsolatedProjects
import org.cyclonedx.gradle.CyclonedxAggregateTask
import org.cyclonedx.gradle.CyclonedxDirectTask

plugins {
    java
}

val verificationOnlyTasks = setOf("check", "qualityFast", "qualityCheck", "qualityGate", "qualityFix", "qualityReport")
val requestedTasks = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
val verificationOnly = requestedTasks.isNotEmpty() && requestedTasks.all { it in verificationOnlyTasks }

val rootUnderIsolatedProjects = path == ":" && IsolatedProjects.isEnabled(providers)

if (!verificationOnly && !rootUnderIsolatedProjects) {
    pluginManager.apply("org.cyclonedx.bom")

    tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
        includeConfigs.add(configurations.runtimeClasspath.name)
    }

    tasks.named<CyclonedxAggregateTask>("cyclonedxBom") {
        jsonOutput = layout.buildDirectory.file("reports/sbom/bom.json")
        xmlOutput.unsetConvention()
    }
}
