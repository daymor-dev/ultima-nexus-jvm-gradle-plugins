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

package dev.daymor.ultimanexus.jvm.gradle.task

import org.gradle.api.Named
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import javax.inject.Inject

/**
 * What the export records about one static analysis tool of one project.
 *
 * Every member is a lazy Gradle property or file collection, so nothing is resolved while the build is
 * configured: the tool classpath is resolved when the export task runs, and the configuration cache stores
 * only the declarations.
 */
abstract class QualityToolSpec {

    /** Whether the project applies the tool at all; a tool that is not applied is omitted from the export. Unset means false. */
    @get:Input
    @get:Optional
    abstract val enabled: Property<Boolean>

    @get:Input
    @get:Optional
    abstract val version: Property<String>

    /** Files the tool itself runs from. */
    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    /** Additional files the tool loads rules or plugins from. */
    @get:Classpath
    abstract val extraClasspath: ConfigurableFileCollection

    /** Rule, filter or configuration files in the form they exist on disk (for example the merged ruleset). */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val configFiles: ConfigurableFileCollection

    /**
     * Configuration that has no file of its own, as text. It is written to a stable file below the export
     * directory, so a reader never has to open an archive entry or a temporary file.
     */
    @get:Input
    @get:Optional
    abstract val configText: Property<String>

    @get:Input
    abstract val configProperties: MapProperty<String, String>

    @get:Input
    abstract val settings: MapProperty<String, String>
}

/** What the export records about one source set of one project. */
abstract class QualitySourceSetSpec @Inject constructor(private val sourceSetName: String) : Named {

    @Internal
    override fun getName(): String = sourceSetName

    @get:Input
    abstract val javaSourceDirs: ListProperty<String>

    @get:Input
    abstract val resourceDirs: ListProperty<String>

    @get:Input
    abstract val classesDirs: ListProperty<String>

    @get:Input
    @get:Optional
    abstract val generatedSourcesDir: Property<String>

    /**
     * The absolute paths of the compile classpath. Paths as data, not file inputs: the export only writes the
     * names down and never opens the entries, and the entries include the class directories and jars that
     * other projects' compile tasks produce, which a file input would turn into an undeclared dependency.
     */
    @get:Input
    abstract val compileClasspath: ListProperty<String>

    /**
     * The absolute paths of the runtime classpath (what a test JVM of a test source set needs: the runtime-only
     * dependencies, a test engine and launcher, other projects' outputs), recorded as data like [compileClasspath].
     */
    @get:Input
    abstract val runtimeClasspath: ListProperty<String>

    /** The absolute paths of the annotation processor path, recorded as data like [compileClasspath]. */
    @get:Input
    abstract val annotationProcessorPath: ListProperty<String>

    /** Language level of the toolchain the project compiles with, for example `21`. */
    @get:Input
    @get:Optional
    abstract val toolchainLanguageVersion: Property<String>

    @get:Input
    @get:Optional
    abstract val release: Property<String>

    @get:Input
    @get:Optional
    abstract val sourceCompatibility: Property<String>

    @get:Input
    @get:Optional
    abstract val targetCompatibility: Property<String>

    /** The arguments the compile task passes to javac, in order, including those from argument providers. */
    @get:Input
    abstract val compilerArgs: ListProperty<String>

    @get:Input
    @get:Optional
    abstract val encoding: Property<String>

    /** Rulesets the project's PMD task for this source set uses. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val pmdRuleSetFiles: ConfigurableFileCollection
}
