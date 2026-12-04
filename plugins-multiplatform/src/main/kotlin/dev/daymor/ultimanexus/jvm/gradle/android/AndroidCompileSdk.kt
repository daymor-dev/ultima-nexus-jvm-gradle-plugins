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

package dev.daymor.ultimanexus.jvm.gradle.android

import com.android.build.api.dsl.CompileSdkSpec

/**
 * Applies an [AndroidApiLevel] to the `compileSdk` block of an Android extension.
 *
 * Both the application extension and the Kotlin Multiplatform library target offer
 * `compileSdk { version = release(major) { minorApiLevel = minor } }` (Android Gradle plugin 9.x); the plain
 * integer property cannot carry the minor level.
 *
 * ```kotlin
 * extension.compileSdk { AndroidCompileSdk.apply(this, AndroidApiLevel(37, 1)) }
 * ```
 */
object AndroidCompileSdk {

    /**
     * Sets the compile level.
     *
     * @param spec the receiver of the extension's `compileSdk { }` block.
     * @param level the level to compile against.
     */
    fun apply(spec: CompileSdkSpec, level: AndroidApiLevel) {
        spec.version = if (level.minor == 0) {
            spec.release(level.major)
        } else {
            spec.release(level.major) { minorApiLevel = level.minor }
        }
    }
}
