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
 * Silences the dependency-analysis advice to demote `spotbugs-annotations`
 * from `api` to `implementation`.
 *
 * The analysis reads the ABI and finds no method or field signature naming
 * the annotation, so it concludes consumers cannot need it. They do:
 * `@SuppressFBWarnings` is `RetentionPolicy.CLASS`, so it survives into the
 * published class file and javac reads it again when anything compiles
 * against that class. Only an `api` dependency puts it on the consumer's
 * compile classpath, and without it a consumer using `-Werror` fails on a
 * dangling annotation reference.
 */
object SpotBugsAnnotationAdvice {

    private const val SPOTBUGS_ANNOTATIONS = "com.github.spotbugs:spotbugs-annotations"

    /**
     * Excludes the annotation from incorrect-configuration advice.
     *
     * @param extension the `dependencyAnalysis` extension, or `null`.
     */
    fun allowApi(extension: Any?) {
        AnnotationDrivenDependencyAdvice.excludeIncorrectConfiguration(extension, listOf(SPOTBUGS_ANNOTATIONS))
    }
}
