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

import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys

/**
 * The decisions behind the opt-in Error Prone plugin that need no Gradle model, so they can be unit tested:
 * severity parsing, the NullAway scope options, the `-Werror` policy and the compiler JDK floor.
 */
object ErrorProneSettings {

    /** How a check reports: not at all, as a warning, or as a compile error. */
    enum class Severity { OFF, WARN, ERROR }

    /**
     * Annotation processor output lives under `build/generated`. Error Prone's `excludedPaths` is a regular
     * expression matched against the absolute path of each source file.
     */
    const val DEFAULT_EXCLUDED_PATHS = ".*/build/generated/.*"

    /** Error Prone 2.43 and later run on JDK 21 or later only (errorprone.info/docs/installation). */
    private const val MINIMUM_COMPILER_JDK = 21

    /** First JDK whose javac adds type annotations to symbols itself, which NullAway's JSpecify mode relies on. */
    private const val JDK_WITH_TYPE_ANNOTATIONS = 22

    fun parseSeverity(property: String, text: String): Severity =
        when (text.trim().lowercase()) {
            "off" -> Severity.OFF
            "warn" -> Severity.WARN
            "error" -> Severity.ERROR
            else -> throw IllegalArgumentException(
                "$property must be off, warn or error, but is '$text'."
            )
        }

    /**
     * The `-XepOpt:` options (without the prefix) that configure NullAway's scope. NullAway demands exactly one
     * of `AnnotatedPackages` and `OnlyNullMarked` and fails at start-up otherwise, so the plugin fails earlier,
     * naming the properties to set. Classes annotated `@Generated` are treated as unannotated, which keeps
     * generated code out of the analysis wherever the generator put it.
     */
    fun nullAwayOptions(
        severity: Severity,
        annotatedPackages: List<String>,
        onlyNullMarked: Boolean,
        jspecifyMode: Boolean,
    ): Map<String, String> {
        if (severity == Severity.OFF) return emptyMap()
        require(annotatedPackages.isNotEmpty() || onlyNullMarked) {
            "NullAway needs to know which code to check: set ${PropertyKeys.ErrorProne.NULLAWAY_ANNOTATED_PACKAGES} " +
                "(comma-separated package prefixes) or ${PropertyKeys.ErrorProne.NULLAWAY_ONLY_NULL_MARKED}=true " +
                "(only @NullMarked code), or switch NullAway off with ${PropertyKeys.ErrorProne.NULLAWAY_SEVERITY}=off."
        }
        require(annotatedPackages.isEmpty() || !onlyNullMarked) {
            "NullAway accepts exactly one of ${PropertyKeys.ErrorProne.NULLAWAY_ANNOTATED_PACKAGES} and " +
                "${PropertyKeys.ErrorProne.NULLAWAY_ONLY_NULL_MARKED}; both are set."
        }
        return buildMap {
            if (onlyNullMarked) {
                put("NullAway:OnlyNullMarked", "true")
            } else {
                put("NullAway:AnnotatedPackages", annotatedPackages.joinToString(","))
            }
            if (jspecifyMode) put("NullAway:JSpecifyMode", "true")
            put("NullAway:TreatGeneratedAsUnannotated", "true")
        }
    }

    /**
     * javac counts an Error Prone warning like any other warning, so the `-Werror` of the compile conventions
     * would turn a check reported as `warn` into a build failure, which is `error` by another name. The compile
     * task therefore keeps `-Werror` only while no Error Prone check is at `warn`.
     */
    fun keepsWerror(nullAway: Severity, builtinWarnings: Severity): Boolean =
        nullAway != Severity.WARN && builtinWarnings != Severity.WARN

    fun requireCompilerJdk(jdkVersion: Int) {
        require(jdkVersion >= MINIMUM_COMPILER_JDK) {
            "Error Prone needs a compiler on JDK $MINIMUM_COMPILER_JDK or later, but jdkVersion=$jdkVersion. " +
                "Raise jdkVersion (use options.release to still produce older bytecode) or leave " +
                "${PropertyKeys.ErrorProne.ENABLED} off."
        }
    }

    /** NullAway's JSpecify mode on a javac older than 22 needs `-XDaddTypeAnnotationsToSymbol=true`. */
    fun needsTypeAnnotationsFlag(compilerJdk: Int): Boolean = compilerJdk < JDK_WITH_TYPE_ANNOTATIONS
}
