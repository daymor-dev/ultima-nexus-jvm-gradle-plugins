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
 * The classes the framework's application shell scaffolds for an Android application, named as the manifest needs.
 *
 * The shell writes `MainActivity` always and, for a gated application, `<Name>Application` and
 * `AuthRedirectActivity`. All three live in the application's package, so the manifest names them relative to the
 * namespace (a leading dot). Nothing here looks at the source tree: the processor may not have run when the manifest
 * is generated, so the names are derived from the same two options the processor is given.
 */
object AndroidShell {

    /** The launcher activity of the shell, also the plugin's default. */
    const val MAIN_ACTIVITY: String = ".MainActivity"

    /** The redirect activity of a gated shell. */
    const val REDIRECT_ACTIVITY: String = ".AuthRedirectActivity"

    private val TYPE_NAME = Regex("[A-Z][A-Za-z0-9]{0,39}")

    private val CLASS_NAME = Regex("\\.?[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")

    /**
     * Resolves the `Application` class to register.
     *
     * @param explicit a class named directly, relative (`.MyApplication`) or fully qualified; wins over the shell.
     * @param shellName the shell's application name (`Tickets`), `null` when the shell is not used.
     * @param gated whether the shell gates the app on an account session, which is what makes it scaffold an `Application`.
     * @return the class name for `android:name`, or `null` for none.
     * @throws IllegalArgumentException when a name is not a Kotlin type name.
     */
    fun applicationClass(explicit: String?, shellName: String?, gated: Boolean): String? {
        explicit?.trim()?.takeIf { it.isNotEmpty() }?.let { return className(it, "ultimaNexusJvm.android.applicationClass") }

        val name = shellName?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        require(TYPE_NAME.matches(name)) {
            "ultimaNexusJvm.android.shell '$name' must be a type name of at most 40 letters and digits starting with a capital."
        }
        return if (gated) ".${name}Application" else null
    }

    /**
     * Validates a class name for the manifest.
     *
     * @param value a relative or fully qualified class name.
     * @param property the property it came from, for the message.
     * @return the trimmed name.
     * @throws IllegalArgumentException when it is not a class name.
     */
    fun className(value: String, property: String): String {

        val name = value.trim()

        require(CLASS_NAME.matches(name)) { "$property '$name' is not a class name; use '.MyClass' or 'com.example.MyClass'." }
        return name
    }
}
