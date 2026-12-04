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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * Unit tests for the target-list parsing and the unknown-target message.
 */
class MultiplatformTargetsTest {

    @Test
    fun shouldSplitACommaSeparatedList() {
        assertThat(MultiplatformTargets.parse("jvm,linuxX64,wasmJs"))
            .containsExactly("jvm", "linuxX64", "wasmJs")
    }

    @Test
    fun shouldKeepTheOrderTheTargetsWereWrittenIn() {
        assertThat(MultiplatformTargets.parse("wasmJs,jvm")).containsExactly("wasmJs", "jvm")
    }

    @Test
    fun shouldTrimSurroundingWhitespaceSoAReadableListStillWorks() {
        assertThat(MultiplatformTargets.parse("jvm , linuxX64")).containsExactly("jvm", "linuxX64")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "   ", ",", " , "])
    fun shouldYieldNoTargetsWhenTheListNamesNone(targets: String) {
        assertThat(MultiplatformTargets.parse(targets)).isEmpty()
    }

    @Test
    fun shouldIgnoreAnEmptyEntryFromATrailingComma() {
        assertThat(MultiplatformTargets.parse("jvm,")).containsExactly("jvm")
    }

    @Test
    fun shouldParseEveryTargetInTheDefaultList() {
        assertThat(MultiplatformTargets.parse(Defaults.Multiplatform.DEFAULT_TARGETS))
            .containsExactly("jvm", "android", "iosArm64", "iosSimulatorArm64", "wasmJs")
    }

    @Test
    fun shouldReportAnAndroidTargetSoTheGradlePluginIsApplied() {
        assertThat(MultiplatformTargets.declaresAndroid("jvm,android,wasmJs")).isTrue()
    }

    @Test
    fun shouldReportNoAndroidTargetWhenTheListOmitsIt() {
        assertThat(MultiplatformTargets.declaresAndroid("jvm,wasmJs")).isFalse()
    }

    @ParameterizedTest
    @ValueSource(strings = ["ANDROID", "Android", " android "])
    fun shouldReportAnAndroidTargetWhateverTheCasingAndSpacing(targets: String) {
        assertThat(MultiplatformTargets.declaresAndroid(targets)).isTrue()
    }

    @Test
    fun shouldReportAnAndroidTargetInTheDefaultList() {
        assertThat(MultiplatformTargets.declaresAndroid(Defaults.Multiplatform.DEFAULT_TARGETS))
            .`as`("the default list declares Android, so the plugin has to be applied for it")
            .isTrue()
    }

    @Test
    fun shouldNotMatchATargetMerelyContainingTheAndroidName() {
        assertThat(MultiplatformTargets.declaresAndroid("androidNative")).isFalse()
    }

    @Test
    fun shouldDeriveTheNamespaceFromTheModuleCoordinate() {
        assertThat(MultiplatformTargets.defaultNamespace("dev.daymor.ultimanexus.jvm", "kmp-store"))
            .isEqualTo("dev.daymor.ultimanexus.jvm.kmp_store")
    }

    @Test
    fun shouldReplaceCharactersThatAreLegalInACoordinateButNotInAPackage() {
        assertThat(MultiplatformTargets.defaultNamespace("dev.daymor", "kmp-store.sql-delight"))
            .`as`("a hyphen is legal in an artifact name and illegal in a package segment")
            .isEqualTo("dev.daymor.kmp_store.sql_delight")
    }

    @Test
    fun shouldPrefixASegmentStartingWithADigitSoThePackageCompiles() {
        assertThat(MultiplatformTargets.defaultNamespace("dev.daymor", "2fa"))
            .isEqualTo("dev.daymor._2fa")
    }

    @Test
    fun shouldDropAnEmptySegmentSoTheNamespaceHasNoDoubleDot() {
        assertThat(MultiplatformTargets.defaultNamespace("dev..daymor", "store")).isEqualTo("dev.daymor.store")
    }

    @Test
    fun shouldNameThePluginToApplyWhenTheAndroidTargetHasNone() {
        assertThat(MultiplatformTargets.missingAndroidPluginMessage())
            .`as`("the target list and the plugin live in different files, so the message names which one is short")
            .contains("com.android.kotlin.multiplatform.library")
            .contains("ultimaNexusJvm.multiplatform.targets")
    }

    @Test
    fun shouldNameTheOffendingTargetWhenItIsNotRecognised() {
        assertThat(MultiplatformTargets.unknownTargetMessage("jvm11")).contains("jvm11")
    }

    @Test
    fun shouldListWhatIsSupportedSoATypoCanBeCorrected() {
        val message = MultiplatformTargets.unknownTargetMessage("iosArm")

        assertThat(message).`as`("a rejection without the correct spelling leaves the reader stuck")
            .contains("iosArm64")
            .contains("android")
            .contains("wasmJs")
            .contains("ultimaNexusJvm.multiplatform.targets")
    }
}
