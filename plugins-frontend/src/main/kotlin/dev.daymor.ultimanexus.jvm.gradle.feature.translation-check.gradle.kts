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

import java.io.File
import dev.daymor.ultimanexus.jvm.gradle.util.TranslationCompleteness
import org.gradle.work.DisableCachingByDefault

/**
 * Reports which message bundles are missing keys the build expects.
 *
 * Usable on any project: the reference file and any generated key source are
 * configurable, defaulting to the conventional locations. A key source may be a
 * properties file or a Kotlin catalogue holding the words as a map, which is what a
 * multiplatform application keeps them in — no one resource mechanism reaches every
 * target it builds for. A partly translated language is normal during development, so the task
 * warns by default and fails only when asked — which is what makes it useful in CI
 * without blocking a work in progress.
 */

plugins {
    base
}

val translationCheck = extensions.create<TranslationCheckExtension>("translationCheck")

abstract class TranslationCheckExtension {

    /** The bundle basename, without a language suffix. */
    abstract val basename: Property<String>

    /** The directory holding the bundles. */
    abstract val messagesDir: DirectoryProperty

    /** Extra properties files whose keys a language is also expected to cover. */
    abstract val generatedKeySources: ConfigurableFileCollection

    /** Whether a missing key fails the build rather than warning. */
    abstract val strict: Property<Boolean>

    /**
     * Kotlin catalogues holding one `Map<String, String>` per language.
     *
     * A multiplatform application keeps its words as data rather than in bundles, so its languages
     * are maps in a file rather than a file each. Naming one here measures those languages against
     * the keys the build expects, which a directory listing cannot reach.
     */
    abstract val catalogues: ConfigurableFileCollection

    /** Files declaring the keys a catalogue's languages are expected to cover. */
    abstract val catalogueKeySources: ConfigurableFileCollection

    /**
     * The prefix a key must carry to be read from a catalogue key source.
     *
     * A key source is ordinary application code, which also holds dotted strings that are not
     * message keys — a class name, a MIME type, a property path. Naming the namespace keeps those
     * out. Empty reads every dotted string.
     */
    abstract val keyNamespace: Property<String>
}

translationCheck.basename.convention("messages")
translationCheck.messagesDir.convention(layout.projectDirectory.dir("src/main/resources"))
translationCheck.strict.convention(false)
translationCheck.keyNamespace.convention("")
translationCheck.generatedKeySources.from(
    layout.buildDirectory.file("classes/java/main/META-INF/ultima-nexus/messages-template.properties"),
)

@DisableCachingByDefault(because = "Comparing a handful of properties files is cheaper than a cache round-trip")
abstract class CheckTranslationsTask : DefaultTask() {

    @get:Input
    abstract val basename: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val bundles: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generatedKeySources: ConfigurableFileCollection

    @get:Input
    abstract val strict: Property<Boolean>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalogues: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalogueKeySources: ConfigurableFileCollection

    @get:Input
    abstract val keyNamespace: Property<String>

    @get:Internal
    abstract val messagesDir: DirectoryProperty

    @TaskAction
    fun check() {
        val name = basename.get()
        val reference = messagesDir.get().file("$name.properties").asFile
        val namespace = keyNamespace.get()
        val expectedOfCatalogues = catalogueKeySources.files
            .filter(File::isFile)
            .flatMap { source -> TranslationCompleteness.messageKeysOf(source, namespace) }
            .toSet()
        val catalogueReports = catalogues.files
            .filter(File::isFile)
            .flatMap { catalogue -> TranslationCompleteness.reportCatalogue(catalogue, expectedOfCatalogues) }
        val reports = TranslationCompleteness.report(
            reference,
            generatedKeySources.files.filter { it.isFile },
            name,
        ) + catalogueReports

        if (reports.isEmpty()) {
            logger.lifecycle("No translated language found beside ${reference.name}; nothing to check.")
            return
        }
        val complaints = TranslationCompleteness.describe(reports)

        if (complaints.isEmpty()) {
            logger.lifecycle("All ${reports.size} translated language(s) are complete.")
            return
        }
        val message = (listOf("Incomplete translations:") + complaints).joinToString(System.lineSeparator())

        if (strict.get()) {
            throw GradleException(message)
        }
        logger.warn(message)
    }
}

val checkTranslations = tasks.register<CheckTranslationsTask>("checkTranslations") {
    group = "verification"
    description = "Reports message-bundle keys that a translated language does not cover."
    basename.set(translationCheck.basename)
    messagesDir.set(translationCheck.messagesDir)
    strict.set(translationCheck.strict)
    bundles.from(translationCheck.messagesDir.map { dir -> dir.asFileTree.matching { include("**/*.properties") } })
    generatedKeySources.from(translationCheck.generatedKeySources)
    catalogues.from(translationCheck.catalogues)
    catalogueKeySources.from(translationCheck.catalogueKeySources)
    keyNamespace.set(translationCheck.keyNamespace)
    tasks.findByName("classes")?.let { classes -> dependsOn(classes) }
    val referenceExists = translationCheck.messagesDir.file(
        translationCheck.basename.map { name -> "$name.properties" },
    ).map { file -> file.asFile.isFile }
    val hasCatalogue = translationCheck.catalogues.elements.map { files -> files.isNotEmpty() }
    onlyIf("a default-language bundle or a catalogue exists") { referenceExists.get() || hasCatalogue.get() }
}

tasks.named("check") {
    dependsOn(checkTranslations)
}
