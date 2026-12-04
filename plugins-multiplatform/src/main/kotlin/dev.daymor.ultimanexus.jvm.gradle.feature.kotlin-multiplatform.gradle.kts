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

import dev.daymor.ultimanexus.jvm.gradle.android.AndroidApiLevel
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.multiplatform.MultiplatformTargets
import dev.daymor.ultimanexus.jvm.gradle.multiplatform.NativeScopeClash
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform
 *
 * Applies the Kotlin Multiplatform plugin and declares one target set for the
 * whole build, so every multiplatform module in a project agrees on which
 * platforms it ships for instead of each repeating the same block. It is a
 * self-contained convention plugin with no dependency on any particular
 * framework or set of modules — it wires only the Kotlin tool, so it works on
 * any multiplatform library.
 *
 * What it does:
 *   - Applies `org.jetbrains.kotlin.multiplatform`.
 *   - Declares the targets named by
 *     `ultimaNexusJvm.multiplatform.targets` (a comma-separated list), defaulting
 *     to `jvm,android,iosArm64,iosSimulatorArm64,linuxX64,wasmJs` — the platforms
 *     a shared module is normally written for. A module that ships somewhere
 *     narrower names its own list.
 *   - Applies the Android Gradle plugin and declares the Android library target
 *     when the list names `android`, configured from
 *     `ultimaNexusJvm.multiplatform.android.namespace` (defaulting to the
 *     project's group and name), `…android.compileSdk` (default 37; "37.1" for a minor release) and
 *     `…android.minSdk` (default 24). Building that target needs an Android SDK;
 *     the `ios*` targets need Xcode. A build with neither drops them from its
 *     list rather than relying on the default.
 *   - Sets the JVM toolchain from `ultimaNexusJvm.multiplatform.jvmToolchain`
 *     (default 25).
 *   - Configures the module's repositories, including Google's (narrowed to the
 *     Android / androidx groups), which the Compose and androidx artifacts a
 *     multiplatform target resolves are published only to.
 *   - Turns on explicit API mode by default
 *     (`ultimaNexusJvm.multiplatform.explicitApi=false` to opt out), so a
 *     published module cannot leak an unintended public declaration it would then
 *     have to keep.
 *
 * A target the running Kotlin version does not know is reported as a build
 * failure naming the target and what is supported, rather than being skipped —
 * a silently dropped target would publish an artefact missing a platform its
 * consumers asked for.
 *
 * A module that builds a Kotlin/Native target while declaring the Kotlin plugin in
 * its own `plugins` block is warned, because a second module doing the same loads
 * Kotlin's shared Native toolchain service twice and every Native task then fails
 * to be created, with a message naming an internal service type rather than either
 * build file at fault.
 *
 * This plugin adds no dependencies of its own — the consumer declares what its
 * source sets need. Ultima Nexus JVM users who want the generated multiplatform
 * client, frontend and store modules wired in apply the
 * `bundle.ultima-nexus-multiplatform` bundle, which layers those on top.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform")
 * }
 * ```
 */

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("dev.daymor.ultimanexus.jvm.gradle.base.repositories")
}

val requestedTargets = project.findPropertyOrNull(PropertyKeys.Multiplatform.TARGETS)
    ?: Defaults.Multiplatform.DEFAULT_TARGETS

tasks.withType<Test>().configureEach {
    jvmArgs(NATIVE_ACCESS)
}

if (MultiplatformTargets.declaresAndroid(requestedTargets)) {
    apply(plugin = "com.android.kotlin.multiplatform.library")
}

val androidSettings = MultiplatformTargets.AndroidTargetSettings(
    namespace = project.findPropertyOrNull(PropertyKeys.Multiplatform.ANDROID_NAMESPACE)
        ?: MultiplatformTargets.defaultNamespace(project.group.toString(), project.name),
    compileSdk = project.findPropertyOrNull(PropertyKeys.Multiplatform.ANDROID_COMPILE_SDK)
        ?.let { AndroidApiLevel.parse(it, PropertyKeys.Multiplatform.ANDROID_COMPILE_SDK) }
        ?: AndroidApiLevel(Defaults.Multiplatform.DEFAULT_ANDROID_COMPILE_SDK),
    minSdk = project.findPropertyOrNull(PropertyKeys.Multiplatform.ANDROID_MIN_SDK)
        ?.toInt() ?: Defaults.Multiplatform.DEFAULT_ANDROID_MIN_SDK,
)

val jvmToolchainVersion = project.findPropertyOrNull(PropertyKeys.Multiplatform.JVM_TOOLCHAIN)
    ?.toInt() ?: Defaults.Multiplatform.DEFAULT_JVM_TOOLCHAIN

val useExplicitApi = project.findPropertyOrNull(PropertyKeys.Multiplatform.EXPLICIT_API)
    ?.toBoolean() ?: Defaults.Multiplatform.DEFAULT_EXPLICIT_API

if (NativeScopeClash.declaresNativeTarget(requestedTargets)
    && NativeScopeClash.loadedInItsOwnScope(
        KotlinMultiplatformExtension::class.java.classLoader,
        NativeScopeClash::class.java.classLoader,
    )
) {
    logger.warn(NativeScopeClash.message(project.path, requestedTargets))
}

extensions.configure<KotlinMultiplatformExtension> {
    jvmToolchain(jvmToolchainVersion)

    if (useExplicitApi) {
        explicitApi = ExplicitApiMode.Strict
    }
    MultiplatformTargets.declare(this, requestedTargets, androidSettings)
}

/** Grants native access to the code on the class path, which is where Skiko is loaded from. */
private val NATIVE_ACCESS = "--enable-native-access=ALL-UNNAMED"
