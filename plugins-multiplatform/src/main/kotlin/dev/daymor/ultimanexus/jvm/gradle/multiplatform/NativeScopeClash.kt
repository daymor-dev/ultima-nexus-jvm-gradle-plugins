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

/**
 * Detects the plugin-scope arrangement that stops a Kotlin/Native target being built,
 * and explains it in terms of the build files rather than the symptom.
 *
 * Kotlin registers its Native toolchain as a shared Gradle build service. A build
 * service is keyed by the classloader its class came from, and that classloader is
 * decided by the set of plugins a project declares in its own `plugins` block. Two
 * sibling modules that each declare the Kotlin plugin themselves therefore load two
 * classes with the same name from two scopes, the shared service cannot be assigned
 * across them, and because the assignment happens while the task is being created the
 * build fails with `Could not create task ':…:compileKotlinIosArm64'` naming an
 * internal service type — a message that points at neither build file that caused it.
 *
 * The check is deliberately phrased against this project's own classloader. Reading
 * another project's plugins at configuration time is exactly the cross-project access
 * Gradle's Isolated Projects forbids, so the arrangement is inferred from which
 * classloader loaded the Kotlin classes here, which is local state.
 */
object NativeScopeClash {

    /** The settings plugin that loads the Kotlin, Compose and Android plugins once for the whole build. */
    const val CLASSPATH_PLUGIN_ID: String = "dev.daymor.ultimanexus.jvm.gradle.feature.multiplatform-classpath"

    /** The targets that need the Native toolchain, and therefore the shared build service. */
    private val NATIVE_PREFIXES = listOf("ios", "macos", "linux", "watchos", "tvos", "mingw")

    /**
     * Reports whether a target list asks for a Kotlin/Native target.
     *
     * Only a Native target uses the toolchain build service, so a module shipping
     * only `jvm`, `android` and `wasmJs` can never meet the clash and is not warned.
     *
     * @param targets the comma-separated target list.
     * @return true when at least one named target compiles through Kotlin/Native.
     */
    fun declaresNativeTarget(targets: String): Boolean =
        MultiplatformTargets.parse(targets)
            .any { target -> NATIVE_PREFIXES.any { prefix -> target.lowercase().startsWith(prefix) } }

    /**
     * Reports whether the Kotlin plugin reached this project through a scope of its own
     * rather than through one the build shares.
     *
     * A plugin declared once at the root with `apply false` is loaded by a classloader
     * every project shares, and this convention plugin is loaded by that same shared scope
     * or an ancestor of it — so Kotlin's loader is then an ancestor of, or identical to,
     * this plugin's. A plugin declared in a module's own `plugins` block instead arrives
     * through a scope created for that project alone, which sits BELOW the shared one and
     * is therefore not among its ancestors. That is the arrangement duplicating the build
     * service.
     *
     * @param kotlinClassLoader the classloader that loaded a Kotlin plugin class here.
     * @param conventionClassLoader the classloader that loaded this convention plugin.
     * @return true when Kotlin arrived through a scope below the shared one.
     */
    fun loadedInItsOwnScope(kotlinClassLoader: ClassLoader?, conventionClassLoader: ClassLoader?): Boolean {

        if (kotlinClassLoader == null || conventionClassLoader == null) {
            return false
        }
        return !isAncestorOrSame(kotlinClassLoader, conventionClassLoader)
    }

    /**
     * Walks a classloader's parents looking for the candidate ancestor.
     *
     * @param candidate the loader that may be an ancestor, or the same loader.
     * @param loader the loader to walk up from.
     * @return true when the candidate is that loader or one of its parents.
     */
    private fun isAncestorOrSame(candidate: ClassLoader, loader: ClassLoader): Boolean {

        var current: ClassLoader? = loader

        while (current != null) {
            if (current === candidate) {
                return true
            }
            current = current.parent
        }
        return false
    }

    /**
     * Builds the warning naming both halves of the fix.
     *
     * Naming the Android plugin as well is not incidental: moving only the Kotlin plugins
     * to the root leaves Kotlin's Android target in the root scope while the Android
     * Gradle plugin stays in the module's, and applying it then fails with a decoration
     * error about an unrelated class. The two have to share a scope, not merely each have
     * one.
     *
     * @param projectPath the path of the module declaring its own Kotlin plugin.
     * @param targets the comma-separated target list that asked for a Native target.
     * @return the message to warn with.
     */
    fun message(projectPath: String, targets: String): String =
        "Module '$projectPath' declares the Kotlin plugin in its own plugins block while also " +
            "building a Kotlin/Native target (from '$targets'). Kotlin's Native toolchain is a " +
            "shared build service keyed by the classloader its plugin came from, so a second " +
            "module declaring the Kotlin plugin itself loads a second copy and the build fails " +
            "with \"Could not create task ':$projectPath:compileKotlin<target>'\" naming an " +
            "internal service type. Apply the settings plugin '$CLASSPATH_PLUGIN_ID' in settings.gradle.kts, " +
            "which loads them once for every project (the pluginManagement repositories need google(), because the " +
            "Android Gradle plugin it carries is published only there); or, to keep your own plugin versions, declare the Kotlin plugins once in the root build script " +
            "with 'apply false' and leave the version off here. Declare the Android Gradle " +
            "plugin at the root the same way when any module builds an Android target — the " +
            "two must share one scope — and add 'javax.activation:javax.activation-api' to the " +
            "root buildscript classpath, which the Android plugin needs to read the SDK from " +
            "there."
}
