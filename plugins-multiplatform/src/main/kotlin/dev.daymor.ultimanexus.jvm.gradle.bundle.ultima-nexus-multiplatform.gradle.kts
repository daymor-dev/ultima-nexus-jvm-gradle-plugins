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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.multiplatform.ClientStack
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.KmpClientSources
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-multiplatform
 *
 * The Ultima Nexus JVM convenience layer for a generated multiplatform module.
 * It applies `feature.kotlin-multiplatform` for the target wiring, then
 * contributes the framework's multiplatform runtimes so the client, screens and
 * offline repository emitted into this module compile with no hand-written
 * Gradle.
 *
 * Adds to `commonMain` (resolved from the consumer's version catalog when
 * present, otherwise a pinned fallback):
 *   - `kmp-client` — the transport contract the generated client sends through.
 *   - `kmp-frontend` — the presentation-state, validation and navigation types
 *     the generated Compose screens are written against.
 *   - `kmp-store` — the store, queue and sync engine a generated offline
 *     repository is written against.
 *
 * All three are added because the generated files reference each other: the
 * screens call the client, and an offline repository sits between them. A
 * module that generates only a client still resolves the other two without
 * using them, which costs nothing at runtime and removes a wiring decision the
 * consumer has no way to make correctly before generating.
 *
 * `kmp-store` defaults an offline repository to an in-memory store, which is
 * lost when the app is killed. Set
 * `ultimaNexusJvm.multiplatform.durableStore = true` to also resolve
 * `kmp-store-sqldelight`, whose `platformOfflineStores(appName)` opens the
 * durable store of the running platform: SQLite on Android, iOS and the
 * desktop JVM, IndexedDB in the browser. It is opt-in rather than default
 * because it brings SQLDelight's driver for every target, which a client that
 * only ever reads online has no use for.
 *
 * It is added to the source sets of the targets that module is published for
 * (JVM, Android, Apple, Linux, the browser) rather than to `commonMain`, so a
 * build that also declares another target, one the module has no variant for,
 * still resolves. Shared code therefore takes the `OfflineStoreFactory` as a
 * parameter, and each platform's entry point makes it with
 * `platformOfflineStores`.
 *
 * The generated sources themselves come from the application that generates
 * them: set `ultimaNexusJvm.multiplatform.serverProject` to its Gradle path, and
 * the directory that application generates its client into (the application
 * names this module in `ultimaNexusJvm.multiplatform.clientProject`) is added to
 * `commonMain`. Regenerated sources are never written into this module's `src`
 * tree, so none of them is committed; compiling this module compiles the
 * application first. Only the files a user owns — the theme and the per-entity
 * screens — are scaffolded into `src/commonMain/kotlin`, once.
 *
 * A project that is not built on Ultima Nexus JVM applies
 * `feature.kotlin-multiplatform` directly and declares its own dependencies
 * instead of this bundle.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-multiplatform")
 * }
 * ```
 */

plugins {
    id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform")
    id("dev.daymor.ultimanexus.jvm.gradle.check.format-kotlin")
}

val libs = getLibsCatalogOrNull(project)

val durableStore = project.findPropertyOrNull(PropertyKeys.Multiplatform.DURABLE_STORE).toBoolean()

val durableStoreSourceSets = listOf("jvmMain", "androidMain", "appleMain", "linuxMain", "wasmJsMain")

fun multiplatformDependency(catalogName: String, fallback: String): Any =
    libs?.let { getLibraryOrNull(it, catalogName) } ?: fallback

val clientStack = project.findPropertyOrNull(PropertyKeys.Multiplatform.CLIENT_STACK)?.toBoolean() ?: true

val clientStackSkip = ClientStack.parseSkip(project.findPropertyOrNull(PropertyKeys.Multiplatform.CLIENT_STACK_SKIP))

val serverProject = project.findPropertyOrNull(PropertyKeys.Multiplatform.SERVER_PROJECT)

val generatedClient = serverProject?.let { KmpClientSources.consume(project, it) }

extensions.configure<KotlinMultiplatformExtension> {
    sourceSets.named("commonMain") {
        generatedClient?.let { kotlin.srcDir(it) }
        dependencies {
            api(multiplatformDependency(CatalogLibrary.KMP_CLIENT, Fallbacks.ULTIMA_NEXUS_JVM_KMP_CLIENT))
            api(multiplatformDependency(CatalogLibrary.KMP_FRONTEND, Fallbacks.ULTIMA_NEXUS_JVM_KMP_FRONTEND))
            api(multiplatformDependency(CatalogLibrary.KMP_STORE, Fallbacks.ULTIMA_NEXUS_JVM_KMP_STORE))
            api(multiplatformDependency(CatalogLibrary.KMP_SHELL, Fallbacks.ULTIMA_NEXUS_JVM_KMP_SHELL))
        }
    }

    if (clientStack) {
        sourceSets.configureEach {
            val stack = ClientStack.librariesFor(name, clientStackSkip)

            if (stack.isNotEmpty()) {
                dependencies {
                    stack.forEach { library -> api(multiplatformDependency(library.catalogName, library.fallback)) }
                }
            }
        }
    }

    if (durableStore) {
        sourceSets.configureEach {
            if (name in durableStoreSourceSets) {
                dependencies {
                    api(
                        multiplatformDependency(
                            CatalogLibrary.KMP_STORE_SQLDELIGHT,
                            Fallbacks.ULTIMA_NEXUS_JVM_KMP_STORE_SQLDELIGHT,
                        )
                    )
                }
            }
        }
    }
}
