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

import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.EnabledWhen
import dev.daymor.ultimanexus.jvm.gradle.util.ExtractSchemaTask
import dev.daymor.ultimanexus.jvm.gradle.util.LocatedUnder
import javax.inject.Inject
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.api.tasks.PathSensitivity
import org.jooq.codegen.gradle.CodegenTask
import org.jooq.meta.jaxb.ForcedType

/**
 * Runs jOOQ's code generator offline against a directory of SQL DDL,
 * generating the type-safe `Tables.*` with no database and no Docker.
 *
 * This is a self-contained convention plugin: it has no dependency on the
 * Ultima Nexus framework, its annotation processor, or any fixed schema
 * location. Point it at any directory of SQL the jOOQ `DDLDatabase` parser
 * understands — Flyway versioned scripts, a Liquibase formatted-SQL
 * changelog, or plain `CREATE TABLE` files — and it generates jOOQ sources
 * into `build/generated-sources/jooq`, wired onto the main source set and
 * ahead of `compileJava`. On top of the bare `org.jooq.jooq-codegen-gradle`
 * plugin it adds the offline `DDLDatabase` wiring, a single-property
 * `scriptsDir`, configuration-cache-safe configuration, and the common
 * generator overrides (package, include / exclude, forced types).
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.jooq-codegen")
 * }
 *
 * jooqCodegenConfig {
 *     scriptsDir = "src/main/resources/db/migration"
 *     basePackage = "com.example.app.jooq"
 *     // Optional jOOQ generator overrides:
 *     excludes = "audit_log"
 *     forcedType {
 *         userType = "com.example.Money"
 *         converter = "com.example.MoneyConverter"
 *         includeExpression = ".*\\.amount"
 *     }
 * }
 * ```
 *
 * A consumer whose schema is itself produced at build time by an annotation
 * processor sets `schemaFromAnnotationProcessor`, and the plugin runs that
 * two-phase build itself:
 *
 * ```kotlin
 * jooqCodegenConfig {
 *     basePackage = "com.example.app.jooq"
 *     schemaFromAnnotationProcessor = true
 *     // Optional — the processor option that selects its schema-only pass:
 *     schemaProcessorOption = "com.example.phase=migrations"
 * }
 * ```
 *
 * The schema-extraction compile is an implementation detail of that switch: it
 * runs the processor with `-proc:only` against a throwaway output directory,
 * feeds what it emits to jOOQ codegen, and the normal compile then builds the
 * adapter against the generated tables. `scriptsDir` is defaulted to the
 * extraction output, so a consumer using this mode does not set it at all.
 *
 * Hand-written sources may reference types only the full build generates (a
 * repository, the jOOQ tables). The schema pass does not generate them, so
 * javac reports those symbols as unresolved; such errors are expected and
 * written to `build/generated-jooq-schema/javac-diagnostics.txt` (logged at
 * `--info`). Any other compile error, a processor that throws, or a pass that
 * emits no `.sql` file fails the build.
 *
 * A consumer whose SQL is produced some other way generates it into a directory
 * first and points `scriptsDir` at it, depending the codegen on that step. The
 * plugin stays unaware of how the SQL was produced.
 */

plugins {
    java
    id("org.jooq.jooq-codegen-gradle")
}

interface JooqForcedType {
    val includeExpression: Property<String>

    val includeTypes: Property<String>

    val name: Property<String>

    val userType: Property<String>

    val converter: Property<String>
}

abstract class JooqCodegenConfigExtension {
    abstract val scriptsDir: Property<String>

    /**
     * Whether the SQL schema is emitted by this project's own annotation
     * processor, requiring a schema-extraction pass before codegen.
     */
    abstract val schemaFromAnnotationProcessor: Property<Boolean>

    /**
     * The `-A` processor option selecting the processor's schema-only pass,
     * without the `-A` prefix. Ignored unless
     * [schemaFromAnnotationProcessor] is set.
     */
    abstract val schemaProcessorOption: Property<String>

    /**
     * The subdirectory of the extraction output holding the emitted SQL.
     * Ignored unless [schemaFromAnnotationProcessor] is set.
     */
    abstract val schemaResourcePath: Property<String>

    abstract val basePackage: Property<String>

    abstract val includes: Property<String>

    abstract val excludes: Property<String>

    abstract val forcedTypes: ListProperty<JooqForcedType>

    @get:Inject
    abstract val objects: ObjectFactory

    fun forcedType(action: Action<JooqForcedType>) {
        val forced = objects.newInstance(JooqForcedType::class.java)
        action.execute(forced)
        forcedTypes.add(forced)
    }
}

val config = extensions.create<JooqCodegenConfigExtension>("jooqCodegenConfig")
config.schemaFromAnnotationProcessor.convention(false)
config.schemaResourcePath.convention("classes/META-INF/db")
config.basePackage.convention("${project.group}.jooq")

val schemaExtractionDir = layout.buildDirectory.dir("generated-jooq-schema")

config.scriptsDir.convention(
    config.schemaFromAnnotationProcessor.map { fromProcessor ->
        if (fromProcessor) {
            schemaExtractionDir.get().asFile.path + "/" + config.schemaResourcePath.get()
        } else {
            layout.projectDirectory.dir("src/main/resources/db/migration").asFile.path
        }
    }
)

val jooqMetaExtensions: Any =
    getLibsCatalogOrNull(project)?.let { getLibraryOrNull(it, "jooq-meta-extensions") }
        ?: Fallbacks.JOOQ_META_EXTENSIONS
dependencies {
    "jooqCodegen"(jooqMetaExtensions)
}

val migrationScripts = "**.sql"
val generatedJooqDir = layout.buildDirectory.dir("generated-sources/jooq").get().asFile.path

jooq {
    configuration {
        generator {
            target {
                setDirectory(generatedJooqDir)
            }
        }
    }
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(tasks.named("jooqCodegen"))
}

fun resolveScriptsDir(): Directory {
    val configured = config.scriptsDir.get()
    return if (File(configured).isAbsolute) {
        layout.dir(provider { File(configured) }).get()
    } else {
        layout.projectDirectory.dir(configured)
    }
}

val projectJavaLauncher =
    extensions.getByType<JavaToolchainService>().launcherFor(extensions.getByType<JavaPluginExtension>().toolchain)

val extractJooqSchema =
    tasks.register<ExtractSchemaTask>("extractJooqSchema") {
        group = "build"
        description = "Runs the annotation processor in its schema-only pass so jOOQ codegen has a schema."

        sources.from(sourceSets["main"].allJava.matching { exclude(LocatedUnder(generatedJooqDir)) })
        classpath.from(configurations.named("compileClasspath"))
        processorPath.from(configurations.named("annotationProcessor"))
        processorOption.set(config.schemaProcessorOption)
        encoding.convention("UTF-8")
        schemaResourcePath.set(config.schemaResourcePath)
        schemaFileExtension.set("sql")
        schemaName.set("SQL schema")
        javaLauncher.convention(projectJavaLauncher)
        outputDirectory.set(schemaExtractionDir)
        onlyIf(
            "the schema is emitted by this project's annotation processor",
            EnabledWhen(config.schemaFromAnnotationProcessor)
        )
    }

tasks.named("jooqCodegen") { dependsOn(extractJooqSchema) }

plugins.withId("com.autonomousapps.dependency-analysis") {
    afterEvaluate {
        tasks.named("explodeCodeSourceMain") {
            dependsOn(tasks.named("jooqCodegen"))
        }
    }
}

tasks.withType<Checkstyle>().configureEach { exclude("**/jooq/**") }
tasks.withType<Pmd>().configureEach { exclude("**/jooq/**") }

afterEvaluate {
    val scriptsGlob = resolveScriptsDir().asFile.path + "/" + migrationScripts
    val resolvedPackage = config.basePackage.get()
    val resolvedIncludes = config.includes.orNull
    val resolvedExcludes = config.excludes.orNull
    val resolvedForcedTypes = config.forcedTypes.get().map { forced ->
        ForcedType().apply {
            forced.name.orNull?.let { setName(it) }
            forced.userType.orNull?.let { setUserType(it) }
            forced.converter.orNull?.let { setConverter(it) }
            forced.includeExpression.orNull?.let { setIncludeExpression(it) }
            forced.includeTypes.orNull?.let { setIncludeTypes(it) }
        }
    }
    jooq {
        configuration {
            generator {
                database {
                    setName("org.jooq.meta.extensions.ddl.DDLDatabase")
                    properties {
                        property {
                            setKey("scripts")
                            setValue(scriptsGlob)
                        }
                        property {
                            setKey("sort")
                            setValue("flyway")
                        }
                        property {
                            setKey("defaultNameCase")
                            setValue("lower")
                        }
                        property {
                            setKey("unqualifiedSchema")
                            setValue("none")
                        }
                    }
                    resolvedIncludes?.let { setIncludes(it) }
                    resolvedExcludes?.let { setExcludes(it) }
                    if (resolvedForcedTypes.isNotEmpty()) {
                        forcedTypes.addAll(resolvedForcedTypes)
                    }
                }
                target {
                    setPackageName(resolvedPackage)
                }
            }
        }
    }
    tasks.named<CodegenTask>("jooqCodegen") {
        inputs.files(fileTree(resolveScriptsDir()) { include(migrationScripts) })
            .withPropertyName("scriptsDir")
            .withPathSensitivity(PathSensitivity.RELATIVE)
            .optional()
    }
}
