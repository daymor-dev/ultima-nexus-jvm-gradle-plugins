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

/**
 * Resolves the two names that identify an Android application.
 *
 * They are separate on purpose and easy to conflate. The application id is the
 * installed app's identity — what the device and `adb` know it by, and what can
 * never change once published — while the namespace only says which package the
 * generated `R` and `BuildConfig` classes land in. Defaulting one to the other is
 * a convenience, not an equivalence.
 *
 * Extracted from the plugin script so the rule can be tested without an Android
 * SDK. It previously lived inline, where a local named `applicationId` was
 * shadowed by the DSL property of the same name inside `defaultConfig { }`: the
 * assignment read the property it was assigning, silently left the id unset, and
 * the namespace then became the application id by fallback. A build with both
 * names configured produced an app installed under the wrong identity.
 *
 * ```kotlin
 * val identity = AndroidApplicationIdentity.resolve(configuredId = null, group = "com.example.app")
 * ```
 */
object AndroidApplicationIdentity {

    /**
     * The application's resolved identity.
     *
     * @property applicationId the installed app's identity.
     * @property namespace the package the generated `R` and `BuildConfig` land in.
     */
    data class Names(val applicationId: String, val namespace: String)

    /**
     * Resolves the application id and namespace from what the build declared.
     *
     * @param configuredId the declared application id, or `null` to use [group].
     * @param group the project's group, the fallback identity.
     * @param configuredNamespace the declared namespace, or `null` to reuse the id.
     * @return the resolved pair.
     * @throws IllegalArgumentException when no identity can be resolved.
     */
    fun resolve(configuredId: String?, group: String, configuredNamespace: String? = null): Names {
        val applicationId = configuredId?.takeIf { it.isNotBlank() } ?: group

        require(applicationId.isNotBlank()) { MISSING_IDENTITY }

        return Names(
            applicationId = applicationId,
            namespace = configuredNamespace?.takeIf { it.isNotBlank() } ?: applicationId,
        )
    }

    /** Names what to set when neither an application id nor a group is present. */
    const val MISSING_IDENTITY: String =
        "An Android application needs an application id. Set ultimaNexusJvm.android.applicationId, " +
            "or give the project a group."
}
