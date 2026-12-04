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

package dev.daymor.ultimanexus.jvm.gradle.multiplatform

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks

/**
 * The HTTP client stack a multiplatform application needs beside the framework's client runtime.
 *
 * `kmp-client` brings the Ktor core, not an engine: an engine is a platform choice, and a shared module that
 * names none runs on no target. Every application that follows the framework then declares the same per-target
 * lines, and the same catalog entries to feed them. This maps each source set to the libraries that belong in it,
 * so the bundle declares them once and a consumer's catalog stays free of them.
 *
 * Kept apart from the convention script so the mapping can be unit tested without a Gradle build.
 */
object ClientStack {

    /**
     * One library of the stack.
     *
     * @property catalogName the alias looked up in the consumer's version catalog first, so a consumer that pins
     *   its own version keeps it.
     * @property fallback the `group:artifact:version` used when the catalog has no such alias.
     */
    data class Library(val catalogName: String, val fallback: String)

    private val CONTENT_NEGOTIATION =
        Library(CatalogLibrary.KTOR_CLIENT_CONTENT_NEGOTIATION, Fallbacks.KTOR_CLIENT_CONTENT_NEGOTIATION)

    private val JSON =
        Library(CatalogLibrary.KTOR_SERIALIZATION_KOTLINX_JSON, Fallbacks.KTOR_SERIALIZATION_KOTLINX_JSON)

    private val OKHTTP = Library(CatalogLibrary.KTOR_CLIENT_OKHTTP, Fallbacks.KTOR_CLIENT_OKHTTP)

    private val DARWIN = Library(CatalogLibrary.KTOR_CLIENT_DARWIN, Fallbacks.KTOR_CLIENT_DARWIN)

    private val BROWSER_ENGINE = Library(CatalogLibrary.KTOR_CLIENT_JS, Fallbacks.KTOR_CLIENT_JS)

    private val BROWSER_BINDINGS = Library(CatalogLibrary.KOTLINX_BROWSER, Fallbacks.KOTLINX_BROWSER)

    private val BY_SOURCE_SET: Map<String, List<Library>> = mapOf(
        "commonMain" to listOf(CONTENT_NEGOTIATION, JSON),
        "jvmMain" to listOf(OKHTTP),
        "androidMain" to listOf(OKHTTP),
        "appleMain" to listOf(DARWIN),
        "wasmJsMain" to listOf(BROWSER_ENGINE, BROWSER_BINDINGS),
    )

    /** The source sets that receive a library, in declaration order. */
    val SOURCE_SETS: List<String> = BY_SOURCE_SET.keys.toList()

    /**
     * The libraries a source set receives.
     *
     * @param sourceSetName the Kotlin source set name, for example `wasmJsMain`.
     * @param skip source sets the build opted out of, see [parseSkip].
     * @return its libraries, empty for a source set the stack does not touch (a Linux target has no engine here).
     */
    fun librariesFor(sourceSetName: String, skip: Set<String> = emptySet()): List<Library> =
        if (sourceSetName in skip) emptyList() else BY_SOURCE_SET[sourceSetName].orEmpty()

    /**
     * Parses the source sets a build opts out of.
     *
     * An application that brings its own engine on one platform (the desktop JVM with CIO, say) skips that source set
     * rather than carrying two engines, which Ktor would choose between by class-path order.
     *
     * @param raw the comma-separated source set names; blank for none.
     * @return the names.
     * @throws IllegalArgumentException for a name that is not one of [SOURCE_SETS], so a typo cannot silently keep an engine.
     */
    fun parseSkip(raw: String?): Set<String> =
        raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.onEach { name ->
            require(name in BY_SOURCE_SET) {
                "ultimaNexusJvm.multiplatform.clientStack.skip names '$name', which is not one of $SOURCE_SETS."
            }
        }.toSet()
}
