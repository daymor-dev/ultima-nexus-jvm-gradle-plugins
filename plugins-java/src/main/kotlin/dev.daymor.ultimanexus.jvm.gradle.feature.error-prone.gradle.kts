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
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.FallbackVersions
import dev.daymor.ultimanexus.jvm.gradle.util.ErrorProneSettings
import dev.daymor.ultimanexus.jvm.gradle.util.ErrorProneSettings.Severity
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.error-prone
 *
 * Opt-in Error Prone with NullAway on the Java compile tasks. The compile-java plugin applies it when
 * `errorprone.enabled=true`; applying it directly is the same opt-in. Nothing changes for a build that does
 * neither. The `net.ltgt.errorprone` plugin does the wiring (forked compiler with the `--add-exports` and
 * `--add-opens` flags of the JDK, `-XDcompilePolicy=simple`, the `errorprone` configuration).
 *
 * Extension configuration (every value has a gradle.properties key, see docs/error-prone.adoc):
 *     errorProneConfig {
 *         nullAwaySeverity.set("error")           // off | warn | error
 *         nullAwayAnnotatedPackages.set(listOf("com.example"))
 *     }
 *
 * Error Prone runs on the main compile task only (all source sets with `errorprone.testCode=true`, without
 * NullAway), skips annotation processor output (`errorprone.excludedPaths`, default `build/generated`), and
 * `-Werror` of the compile conventions is kept unless a check is reported as a warning.
 */
plugins {
    java
    id("dev.daymor.ultimanexus.jvm.gradle.feature.compile-java")
    id("net.ltgt.errorprone")
}

interface ErrorProneConfigExtension {
    val version: Property<String>
    val nullAwayVersion: Property<String>
    val nullAwaySeverity: Property<String>
    val nullAwayAnnotatedPackages: ListProperty<String>
    val nullAwayOnlyNullMarked: Property<Boolean>
    val nullAwayJspecifyMode: Property<Boolean>
    val builtinWarnings: Property<String>
    val testCode: Property<Boolean>
    val excludedPaths: Property<String>
}

val errorProneConfig = extensions.create<ErrorProneConfigExtension>("errorProneConfig")

fun property(key: String): Provider<String> = providers.gradleProperty(key)

errorProneConfig.version.convention(property(PropertyKeys.ErrorProne.VERSION).orElse(FallbackVersions.ERROR_PRONE))
errorProneConfig.nullAwayVersion.convention(
    property(PropertyKeys.ErrorProne.NULLAWAY_VERSION).orElse(FallbackVersions.NULLAWAY)
)
errorProneConfig.nullAwaySeverity.convention(property(PropertyKeys.ErrorProne.NULLAWAY_SEVERITY).orElse("error"))
errorProneConfig.nullAwayAnnotatedPackages.convention(
    property(PropertyKeys.ErrorProne.NULLAWAY_ANNOTATED_PACKAGES).map { list ->
        list.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }.orElse(emptyList())
)
errorProneConfig.nullAwayOnlyNullMarked.convention(
    property(PropertyKeys.ErrorProne.NULLAWAY_ONLY_NULL_MARKED).map { it.toBoolean() }.orElse(false)
)
errorProneConfig.nullAwayJspecifyMode.convention(
    property(PropertyKeys.ErrorProne.NULLAWAY_JSPECIFY_MODE).map { it.toBoolean() }.orElse(false)
)
errorProneConfig.builtinWarnings.convention(property(PropertyKeys.ErrorProne.BUILTIN_WARNINGS).orElse("off"))
errorProneConfig.testCode.convention(property(PropertyKeys.ErrorProne.TEST_CODE).map { it.toBoolean() }.orElse(false))
errorProneConfig.excludedPaths.convention(
    property(PropertyKeys.ErrorProne.EXCLUDED_PATHS).orElse(ErrorProneSettings.DEFAULT_EXCLUDED_PATHS)
)

val compilerJdk: Provider<Int> = java.toolchain.languageVersion.map { it.asInt() }

dependencies {
    addProvider(
        "errorprone",
        errorProneConfig.version.map { "com.google.errorprone:error_prone_core:$it" },
    )
    addProvider(
        "errorprone",
        errorProneConfig.nullAwayVersion.zip(errorProneConfig.nullAwaySeverity) { version, severity ->
            "com.uber.nullaway:nullaway:$version".takeIf {
                ErrorProneSettings.parseSeverity(PropertyKeys.ErrorProne.NULLAWAY_SEVERITY, severity) != Severity.OFF
            }
        },
    )
}

tasks.withType<JavaCompile>().configureEach {
    val mainTask = name == sourceSets.main.get().compileJavaTaskName
    val analysed = mainTask || (errorProneConfig.testCode.get() && !name.contains("Aot"))
    options.errorprone.enabled.set(analysed)
    if (!analysed) return@configureEach

    ErrorProneSettings.requireCompilerJdk(compilerJdk.get())

    val nullAway = if (mainTask) {
        ErrorProneSettings.parseSeverity(PropertyKeys.ErrorProne.NULLAWAY_SEVERITY, errorProneConfig.nullAwaySeverity.get())
    } else {
        Severity.OFF
    }
    val builtinWarnings =
        ErrorProneSettings.parseSeverity(PropertyKeys.ErrorProne.BUILTIN_WARNINGS, errorProneConfig.builtinWarnings.get())
    val jspecifyMode = errorProneConfig.nullAwayJspecifyMode.get()

    options.errorprone {
        excludedPaths.set(errorProneConfig.excludedPaths)
        disableWarningsInGeneratedCode.set(true)
        disableAllWarnings.set(builtinWarnings == Severity.OFF)
        if (nullAway != Severity.OFF) {
            check("NullAway", if (nullAway == Severity.ERROR) CheckSeverity.ERROR else CheckSeverity.WARN)
            ErrorProneSettings.nullAwayOptions(
                nullAway,
                errorProneConfig.nullAwayAnnotatedPackages.get(),
                errorProneConfig.nullAwayOnlyNullMarked.get(),
                jspecifyMode,
            ).forEach { (name, value) -> option(name, value) }
            if (jspecifyMode && ErrorProneSettings.needsTypeAnnotationsFlag(compilerJdk.get())) {
                options.compilerArgs.add("-XDaddTypeAnnotationsToSymbol=true")
            }
        }
    }
    if (!ErrorProneSettings.keepsWerror(nullAway, builtinWarnings)) {
        options.compilerArgs.remove("-Werror")
    }
}
