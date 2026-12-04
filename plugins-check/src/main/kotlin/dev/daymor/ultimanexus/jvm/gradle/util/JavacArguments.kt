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

/**
 * Computes the javac arguments a Gradle compile task passes on beyond the ones it was handed explicitly.
 *
 * Gradle turns several boolean compile options into javac flags on its own (`-g`, `-deprecation`, `-nowarn`),
 * so the explicit `compilerArgs` alone do not describe the compiler invocation. Encoding and release level are
 * not included: they are exported as separate keys.
 */
object JavacArguments {

    /**
     * @param compilerArgs the task's `options.compilerArgs`
     * @param providerArgs the arguments contributed by the task's argument providers, in provider order
     * @param debug whether Gradle passes `-g`
     * @param deprecation whether Gradle passes `-deprecation`
     * @param warnings false when Gradle passes `-nowarn`
     * @return the arguments in the order javac receives them, each flag at most once
     */
    fun effective(
        compilerArgs: List<String>,
        providerArgs: List<String>,
        debug: Boolean,
        deprecation: Boolean,
        warnings: Boolean,
    ): List<String> {
        val implied = buildList {
            if (debug) add("-g")
            if (deprecation) add("-deprecation")
            if (!warnings) add("-nowarn")
        }
        val explicit = compilerArgs + providerArgs
        return implied.filterNot { it in explicit } + explicit
    }
}
