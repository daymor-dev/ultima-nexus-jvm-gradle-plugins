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

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidApiLevel
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidCompileSdk
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import org.gradle.api.InvalidUserDataException
import org.gradle.api.plugins.ExtensionAware
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Turns a comma-separated target list into declared Kotlin Multiplatform targets.
 *
 * Kept apart from the convention script so the parsing and the unknown-target
 * rule can be unit tested: a precompiled script plugin only runs inside a real
 * Gradle build, which is a slow and awkward place to assert that a typo is
 * rejected.
 */
object MultiplatformTargets {

    /** Reads the wasmJs browser target, which is still behind an opt-in DSL marker. */
    private const val WASM_JS = "wasmjs"

    /** Reads the Android target, whose declaration needs settings the other targets do not. */
    private const val ANDROID = "android"

    /**
     * Declares every named target on the extension.
     *
     * @param extension the Kotlin Multiplatform extension to configure.
     * @param targets a comma-separated target list, for example `"jvm,linuxX64"`.
     * @param android the settings the Android target needs, applied only when one is named.
     * @throws InvalidUserDataException when a name is not a target this plugin knows.
     */
    @Suppress("DEPRECATION")
    @OptIn(ExperimentalWasmDsl::class)
    fun declare(extension: KotlinMultiplatformExtension, targets: String, android: AndroidTargetSettings) {
        for (target in parse(targets)) {
            when (target.lowercase()) {
                "jvm" -> extension.jvm()
                "linuxx64" -> extension.linuxX64()
                "linuxarm64" -> extension.linuxArm64()
                "macosx64" -> extension.macosX64()
                "macosarm64" -> extension.macosArm64()
                "iosx64" -> extension.iosX64()
                "iosarm64" -> extension.iosArm64()
                "iossimulatorarm64" -> extension.iosSimulatorArm64()
                ANDROID -> declareAndroid(extension, android)
                WASM_JS -> extension.wasmJs {
                    browser()
                    binaries.executable()
                }
                else -> throw InvalidUserDataException(unknownTargetMessage(target))
            }
        }
    }

    /**
     * Declares the Android target, which unlike the others cannot be declared bare.
     *
     * Reached through the extension container rather than a typed accessor because the function
     * is contributed by the Android Gradle plugin at apply time: naming it directly would make
     * this class fail to load in a build that declares no Android target and therefore has no
     * reason to carry that plugin.
     *
     * @param extension the Kotlin Multiplatform extension to configure.
     * @param settings the namespace and API levels to declare the target with.
     * @throws InvalidUserDataException when the Android Gradle plugin is not on the classpath.
     */
    private fun declareAndroid(extension: KotlinMultiplatformExtension, settings: AndroidTargetSettings) {
        val target = (extension as ExtensionAware).extensions.findByName(ANDROID)
            ?: throw InvalidUserDataException(missingAndroidPluginMessage())

        (target as KotlinMultiplatformAndroidLibraryTarget).apply {
            namespace = settings.namespace
            compileSdk { AndroidCompileSdk.apply(this, settings.compileSdk) }
            minSdk = settings.minSdk

            withHostTest { }
        }
    }

    /**
     * Reports whether a target list asks for the Android target.
     *
     * Read before the extension is configured, so the build script can apply the Android Gradle
     * plugin only for the modules that need it.
     *
     * @param targets the comma-separated list.
     * @return true when one of the names is the Android target.
     */
    fun declaresAndroid(targets: String): Boolean =
        parse(targets).any { it.lowercase() == ANDROID }

    /**
     * Derives an Android namespace from a module's Maven coordinate.
     *
     * The namespace has to be a valid Java package and unique across everything assembled into
     * one application, which is exactly the guarantee a group and artifact name already carry.
     * Characters legal in a coordinate but not in a package become underscores, and a leading
     * digit is prefixed, so a name that is fine on Maven cannot emit a manifest that will not
     * compile.
     *
     * @param group the module's Maven group.
     * @param name the module's Maven artifact name.
     * @return the namespace to declare the Android target with.
     */
    fun defaultNamespace(group: String, name: String): String =
        "$group.$name".split('.')
            .filter(String::isNotEmpty)
            .joinToString(".") { segment -> sanitiseSegment(segment) }

    /**
     * Makes one dotted segment of a coordinate legal as a Java package segment.
     *
     * @param segment the raw segment.
     * @return the segment with illegal characters replaced.
     */
    private fun sanitiseSegment(segment: String): String {

        val sanitised = segment.map { character -> if (character.isLetterOrDigit()) character else '_' }
            .joinToString("")

        return if (sanitised.first().isDigit()) "_$sanitised" else sanitised
    }

    /**
     * Builds the failure message for an Android target declared without its Gradle plugin.
     *
     * Names the plugin to apply rather than only reporting the absence, because the target list
     * and the plugin that serves it are set in two different files and the reader has to be told
     * which one is missing the entry.
     *
     * @return the message to fail the build with.
     */
    fun missingAndroidPluginMessage(): String =
        "The 'android' target needs the Android Gradle plugin. Apply " +
            "'com.android.kotlin.multiplatform.library' in the module's plugins block, or drop " +
            "'android' from '${PropertyKeys.Multiplatform.TARGETS}'."

    /**
     * The settings the Android target is declared with.
     *
     * A dedicated type rather than three parameters because they are read together from three
     * properties, and passing them as one value keeps the call from depending on their order.
     *
     * @property namespace the package the generated Android resources and manifest belong to.
     * @property compileSdk the API level, with its minor release when a library needs one, the shared code is compiled against.
     * @property minSdk the oldest API level the shared code runs on.
     */
    data class AndroidTargetSettings(val namespace: String, val compileSdk: AndroidApiLevel, val minSdk: Int)

    /**
     * Splits a target list, ignoring blank entries and surrounding whitespace.
     *
     * @param targets the comma-separated list.
     * @return the named targets, in the order they were written.
     */
    fun parse(targets: String): List<String> =
        targets.split(',').map(String::trim).filter(String::isNotEmpty)

    /**
     * Builds the failure message for a target this plugin does not know.
     *
     * Names what is supported rather than only what failed, because the usual
     * cause is a typo or a casing slip and the reader needs the correct
     * spelling, not just a rejection.
     *
     * @param target the unrecognised target name.
     * @return the message to fail the build with.
     */
    fun unknownTargetMessage(target: String): String =
        "Unknown Kotlin Multiplatform target '$target'. Supported: $SUPPORTED. " +
            "Set them with '${PropertyKeys.Multiplatform.TARGETS}' as a comma-separated list."

    /** The target names [declare] accepts, in the spelling a consumer should write. */
    private const val SUPPORTED =
        "jvm, android, linuxX64, linuxArm64, macosX64, macosArm64, iosX64, iosArm64, " +
            "iosSimulatorArm64, wasmJs"
}
