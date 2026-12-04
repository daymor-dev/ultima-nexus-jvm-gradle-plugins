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

/**
 * Keeps generated migrations append-only across builds, the way Gradle's dependency locking keeps
 * resolved versions stable: a committed lock file records, per version, the script each generated migration
 * was given and the shape it has — a created table's columns, keys and indexes, the columns a later script
 * added to it, the foreign keys a script added — and the generator reads it back so an existing script is
 * never renumbered and never regenerated with different content. A column added to a table is emitted as a
 * new additive script at the next free version, not as an edit of the table's creation.
 *
 * A code generator that emits versioned migrations while compiling — a javac annotation processor, or a
 * Kotlin symbol processor when the project applies KSP — is handed the committed lock's path through a
 * processor option; it gives every script the lock
 * names its recorded version and content, gives new work the next free version, and writes the updated lock
 * beside its output. The plugin then:
 *
 * - `updateMigrationLock` — copies the updated lock over the committed one; run it after adding a table or a column
 *   and commit the result.
 * - `verifyMigrationLock` — part of `check`: fails when the committed lock is missing a script the build now
 *   generates, so a new table or column cannot reach a database under a version nobody recorded.
 *
 * Framework-agnostic: the lock's location, the generator's output and the option name are extension
 * properties. The defaults match a generator writing `META-INF/db/migration.lock` to its output (the javac
 * class output, or KSP's generated resources) and reading the option `ultimanexus.migration.lock`.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.migration-lock")
 * }
 * ```
 * ```bash
 * ./gradlew updateMigrationLock   # after adding a table
 * ```
 */

plugins {
    java
}

abstract class MigrationLockExtension {
    /** The committed lock file. */
    abstract val lockFile: RegularFileProperty

    /** The lock the generator writes after a build. */
    abstract val generatedLock: RegularFileProperty

    /** The processor option the committed lock's path is passed under. */
    abstract val processorOption: Property<String>
}

val migrationLock = extensions.create<MigrationLockExtension>("migrationLock")
migrationLock.lockFile.convention(layout.projectDirectory.file("migrations.lock"))
migrationLock.generatedLock.convention(layout.buildDirectory.file("classes/java/main/META-INF/db/migration.lock"))
migrationLock.processorOption.convention("ultimanexus.migration.lock")

/**
 * Passes the committed lock's path to a processor and makes its content an input of the compilation, so
 * editing the lock re-runs the generator. The lock is a file collection rather than a single input file:
 * the first build of a project has no lock yet, and a missing single input file fails task validation.
 */
class MigrationLockArgument(
    @get:Input val option: Provider<String>,
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) val lock: FileCollection,
    @get:Input val prefix: String,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> =
        listOf("$prefix${option.get()}=${lock.singleFile.absolutePath}")
}

val committedLock = files(migrationLock.lockFile)

tasks.named<JavaCompile>("compileJava") {
    options.compilerArgumentProviders.add(MigrationLockArgument(migrationLock.processorOption, committedLock, "-A"))
}

pluginManager.withPlugin("com.google.devtools.ksp") {
    extensions.getByName("ksp").withGroovyBuilder {
        "arg"(MigrationLockArgument(migrationLock.processorOption, committedLock, ""))
    }
    migrationLock.generatedLock.convention(
        layout.buildDirectory.file("generated/ksp/main/resources/META-INF/db/migration.lock")
    )
}

tasks.register("updateMigrationLock") {
    group = "build"
    description = "Records the version of every generated migration script in the committed lock file."
    dependsOn(tasks.named("classes"))
    val committed = migrationLock.lockFile
    val generated = migrationLock.generatedLock
    inputs.files(generated).withPropertyName("generatedLock")
    doNotTrackState("Writes the committed lock back into the source tree")
    doLast {
        val generatedFile = generated.get().asFile
        if (generatedFile.isFile) {
            generatedFile.copyTo(committed.get().asFile, overwrite = true)
        }
    }
}

val verifyMigrationLock = tasks.register("verifyMigrationLock") {
    group = "verification"
    description = "Fails when the committed migration lock does not record every generated migration script."
    dependsOn(tasks.named("classes"))
    val committed = migrationLock.lockFile
    val generated = migrationLock.generatedLock
    val update = "${project.path.trimEnd(':')}:updateMigrationLock"
    inputs.files(committed).withPropertyName("committedLock")
    inputs.files(generated).withPropertyName("generatedLock")
    doLast {
        val generatedFile = generated.get().asFile
        if (!generatedFile.isFile) {
            return@doLast
        }
        val committedFile = committed.get().asFile
        if (!committedFile.isFile || committedFile.readText() != generatedFile.readText()) {
            throw GradleException(
                "The migration lock ${committedFile.name} does not record every generated migration script. " +
                    "Run './gradlew $update' and commit the result."
            )
        }
    }
}

tasks.named("check") { dependsOn(verifyMigrationLock) }
