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

import java.net.URLClassLoader
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * Unit tests for the Kotlin/Native plugin-scope clash detection.
 *
 * The arrangement under test only fails once a second module repeats it, so the
 * detection cannot be proved by building one project — the classloader shapes are
 * driven directly instead.
 */
class NativeScopeClashTest {

    /** A target list naming no Kotlin/Native target at all. */
    private val noNativeTargets = "jvm,android,wasmJs"

    @ParameterizedTest
    @ValueSource(strings = ["iosArm64", "iosSimulatorArm64", "macosArm64", "linuxX64", "mingwX64"])
    fun shouldSeeANativeTargetWhateverPlatformItNames(target: String) {
        assertThat(NativeScopeClash.declaresNativeTarget("jvm,$target")).isTrue()
    }

    @Test
    fun shouldSeeNoNativeTargetInAJvmAndroidAndWebList() {
        assertThat(NativeScopeClash.declaresNativeTarget(noNativeTargets)).isFalse()
    }

    @Test
    fun shouldMatchATargetNameWhateverItsCasing() {
        assertThat(NativeScopeClash.declaresNativeTarget("IOSARM64")).isTrue()
    }

    @Test
    fun shouldSeeNoClashWhenKotlinCameFromTheSameScope() {
        val shared = javaClass.classLoader

        assertThat(NativeScopeClash.loadedInItsOwnScope(shared, shared)).isFalse()
    }

    @Test
    fun shouldSeeNoClashWhenKotlinCameFromAnAncestorScope() {
        val parent = javaClass.classLoader
        val child = URLClassLoader(emptyArray(), parent)

        assertThat(NativeScopeClash.loadedInItsOwnScope(parent, child)).isFalse()
    }

    @Test
    fun shouldSeeAClashWhenKotlinCameFromAScopeBelowTheSharedOne() {
        val shared = javaClass.classLoader
        val ownScope = URLClassLoader(emptyArray(), shared)

        assertThat(NativeScopeClash.loadedInItsOwnScope(ownScope, shared)).isTrue()
    }

    @Test
    fun shouldSeeNoClashWhenEitherClassloaderIsUnknown() {
        assertThat(NativeScopeClash.loadedInItsOwnScope(null, javaClass.classLoader)).isFalse()
        assertThat(NativeScopeClash.loadedInItsOwnScope(javaClass.classLoader, null)).isFalse()
    }

    @Test
    fun shouldNameTheModuleTheFixAndBothPluginsThatMustShareAScope() {
        val message = NativeScopeClash.message(":client", "jvm,iosArm64")

        assertThat(message).contains(":client")
            .contains("jvm,iosArm64")
            .contains("apply false")
            .contains("Android Gradle")
            .contains("javax.activation")
            .`as`("the one-line fix is named before the manual one")
            .contains(NativeScopeClash.CLASSPATH_PLUGIN_ID)
            .`as`("the settings plugin carries the Android plugin, which only Google's repository serves")
            .contains("google()")
    }
}
