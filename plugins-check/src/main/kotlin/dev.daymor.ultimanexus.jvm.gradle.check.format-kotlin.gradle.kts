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

import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.spotless.LazyLicenseHeaderStep
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.createCheckConfiguration
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.resolveCheckJarOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.resolveLicenseHeader
import dev.daymor.ultimanexus.jvm.gradle.util.CheckArtifactUtils.selectLicenseHeader
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull

/**
 * Convention plugin for Kotlin source formatting using Spotless with ktfmt.
 *
 * Formats every `.kt` file under `src/` — every source set of a Kotlin Multiplatform or Kotlin JVM module, tests
 * included — in ktfmt's kotlinlang style at 120 columns, the style the Gradle scripts already follow, and starts
 * each with a licence header. Generated sources under `build/` are left alone.
 *
 * `spotlessCheck` joins `qualityFast`, `qualityCheck` and `qualityGate`, and `spotlessApply` joins
 * `qualityFix`, as for Java.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.check.format-kotlin")
 * }
 * ```
 *
 * The header is, in order of precedence: the project's own text, the contents of the project's own file, or the
 * header the quality-config artifact ships naming the `company` Gradle property — the same one Java sources carry.
 * A project whose sources carry no licence header turns it off, so the formatter neither adds nor checks one:
 * ```kotlin
 * formatKotlinConfig {
 *     licenseHeaderFile = "config/license-header.txt"
 *     licenseHeaderText = "/* Copyright (C) \$YEAR Company */"
 *     licenseHeader = false
 * }
 * ```
 *
 * Or via gradle.properties:
 * ```properties
 * formatKotlin.licenseHeaderFile = config/license-header.txt
 * formatKotlin.licenseHeaderText = /* Copyright (C) $YEAR Company */
 * formatKotlin.licenseHeader = false
 * ```
 */
plugins { id("dev.daymor.ultimanexus.jvm.gradle.check.spotless-base") }

interface FormatKotlinConfigExtension {
    val licenseHeader: Property<Boolean>
    val licenseHeaderFile: Property<String>
    val licenseHeaderText: Property<String>
}

val formatKotlinConfig = extensions.create<FormatKotlinConfigExtension>("formatKotlinConfig")

formatKotlinConfig.licenseHeader.conventionFromProperty(project, PropertyKeys.Format.KOTLIN_LICENSE_HEADER, true)
formatKotlinConfig.licenseHeaderFile.conventionFromProperty(project, PropertyKeys.Format.KOTLIN_LICENSE_HEADER_FILE)
formatKotlinConfig.licenseHeaderText.conventionFromProperty(project, PropertyKeys.Format.KOTLIN_LICENSE_HEADER_TEXT)

val formatConfig = createCheckConfiguration("formatKotlinCheckArtifact", getLibsCatalogOrNull(project))

val company: String = project.findPropertyOrNull(PropertyKeys.Format.COMPANY) ?: ""

val kotlinLicenseHeaderDelimiter = "(package |@file|import )"

spotless.kotlin {
    target("src/**/*.kt")
    ktfmt().kotlinlangStyle().configure { it.setMaxWidth(120) }

    if (formatKotlinConfig.licenseHeader.get()) {
        val headerText = formatKotlinConfig.licenseHeaderText.orNull
        val headerFile = formatKotlinConfig.licenseHeaderFile.orNull?.let(::file)
        addStep(
            LazyLicenseHeaderStep.create(kotlinLicenseHeaderDelimiter) {
                selectLicenseHeader(headerText, headerFile) {
                    resolveLicenseHeader(formatConfig.resolveCheckJarOrNull(), company)
                }
            }
        )
    }
}
