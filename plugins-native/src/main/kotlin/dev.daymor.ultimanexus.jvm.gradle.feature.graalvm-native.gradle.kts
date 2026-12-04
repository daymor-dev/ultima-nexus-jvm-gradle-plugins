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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.graalvm-native
 *
 * Feature plugin for GraalVM Native Image support.
 * Applies the org.graalvm.buildtools.native plugin and configures
 * default native image build settings.
 *
 * Features:
 * - GraalVM Native Image compilation (nativeCompile task)
 * - Native test execution (nativeTest task)
 * - Configurable verbose, quickBuild, and richOutput options
 * - Supports configuration via extension DSL or gradle.properties
 *
 * Extension configuration:
 * ```kotlin
 * graalvmNativeConfig {
 *     verbose.set(false)
 *     quickBuild.set(false)
 *     richOutput.set(true)
 * }
 * ```
 *
 * Or via gradle.properties:
 * ```properties
 * graalvmNative.verbose=false
 * graalvmNative.quickBuild=false
 * graalvmNative.richOutput=true
 * ```
 */
plugins {
    java
    id("org.graalvm.buildtools.native")
}

interface GraalvmNativeConfigExtension {
    val verbose: Property<Boolean>
    val quickBuild: Property<Boolean>
    val richOutput: Property<Boolean>
    val metadataRepository: Property<Boolean>

    /**
     * Memory the native-image compiler may use, as a JVM size string.
     *
     * The closed-world analysis holds the whole reachable graph in memory. Left
     * to its default the compiler takes a share of total RAM, and on a machine
     * also running a build daemon that share is often too small — the build
     * then dies with an out-of-memory kill many minutes in, reporting only an
     * exit code.
     */
    val maxMemory: Property<String>

    /**
     * How many threads the native-image compiler may use.
     *
     * Each one carries its own share of the analysis, so thread count and
     * memory multiply. Left to its default the compiler takes every available
     * processor, which on a machine with more cores than gigabytes is what
     * turns a large [maxMemory] into an out-of-memory kill rather than a
     * faster build.
     */
    val buildParallelism: Property<Int>
}

val graalvmNativeConfig =
    extensions.create<GraalvmNativeConfigExtension>("graalvmNativeConfig")

graalvmNativeConfig.verbose.conventionFromProperty(
    project, PropertyKeys.GraalvmNative.VERBOSE, false
)
graalvmNativeConfig.quickBuild.conventionFromProperty(
    project, PropertyKeys.GraalvmNative.QUICK_BUILD, false
)
graalvmNativeConfig.richOutput.conventionFromProperty(
    project, PropertyKeys.GraalvmNative.RICH_OUTPUT, true
)
graalvmNativeConfig.metadataRepository.conventionFromProperty(
    project, PropertyKeys.GraalvmNative.METADATA_REPOSITORY, false
)
graalvmNativeConfig.maxMemory.convention(
    project.findPropertyOrNull(PropertyKeys.GraalvmNative.MAX_MEMORY) ?: Defaults.GraalvmNative.MAX_MEMORY
)
graalvmNativeConfig.buildParallelism.convention(
    project.findPropertyOrNull(PropertyKeys.GraalvmNative.BUILD_PARALLELISM)?.toInt()
        ?: Defaults.GraalvmNative.BUILD_PARALLELISM
)

graalvmNative {
    metadataRepository {
        enabled.set(graalvmNativeConfig.metadataRepository)
    }

    binaries {
        named("main") {
            verbose.set(graalvmNativeConfig.verbose)
            quickBuild.set(graalvmNativeConfig.quickBuild)
            richOutput.set(graalvmNativeConfig.richOutput)
            buildArgs.add(graalvmNativeConfig.maxMemory.map { "-J-Xmx$it" })
            buildArgs.add(graalvmNativeConfig.buildParallelism.map { "--parallelism=$it" })
        }
    }
}
