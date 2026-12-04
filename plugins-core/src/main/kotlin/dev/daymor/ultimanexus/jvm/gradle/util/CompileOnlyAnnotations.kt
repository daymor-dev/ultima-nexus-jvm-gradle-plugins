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

package dev.daymor.ultimanexus.jvm.gradle.util

import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer

/**
 * Puts a class-retained annotation library on every compile classpath of a
 * project, and on no runtime classpath.
 *
 * An annotation retained in the class file travels with every class it is
 * written on, and javac reads it again whenever it compiles against that class.
 * When the annotation type is missing from that compilation, javac warns that it
 * cannot find the annotation's members, and a build treating warnings as errors
 * fails. Every source set of a Java project compiles against the main classes —
 * the test source sets, and any suite added later — so the library is added to
 * each one's compile-only configuration, not only to the main one.
 *
 * The main source set takes the library through the configuration the caller
 * names: `compileOnly` for an application, which nothing compiles against, and
 * `compileOnlyApi` for a library, whose consumers read the same annotations from
 * its class files.
 *
 * Usage (from a precompiled script plugin):
 * ```kotlin
 * CompileOnlyAnnotations.addTo(project, "com.acme:annotations:1.0", "compileOnlyApi")
 * ```
 */
object CompileOnlyAnnotations {

    /**
     * Adds the annotation library to the main configuration, then to the
     * compile-only configuration of every other source set, present or added
     * later.
     *
     * @param project           the project to configure.
     * @param notation          the library, as a coordinate string or a catalog provider.
     * @param mainConfiguration the configuration the main source set takes it through.
     */
    fun addTo(project: Project, notation: Any, mainConfiguration: String) {
        project.dependencies.add(mainConfiguration, notation)
        project.plugins.withType(JavaPlugin::class.java) {
            project.extensions.getByType(SourceSetContainer::class.java).configureEach {
                if (name != SourceSet.MAIN_SOURCE_SET_NAME) {
                    project.dependencies.add(compileOnlyConfigurationName, notation)
                }
            }
        }
    }
}
