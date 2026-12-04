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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.DependencyScope
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.Archetype
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.AnnotationDrivenDependencyAdvice
import dev.daymor.ultimanexus.jvm.gradle.util.CompileOnlyAnnotations
import dev.daymor.ultimanexus.jvm.gradle.util.JooqSchemaDefaults
import dev.daymor.ultimanexus.jvm.gradle.util.KmpClientSources
import dev.daymor.ultimanexus.jvm.gradle.util.KmpProcessorOptions
import dev.daymor.ultimanexus.jvm.gradle.util.ProcessorOptionArgumentProvider
import dev.daymor.ultimanexus.jvm.gradle.util.ProjectLayout
import dev.daymor.ultimanexus.jvm.gradle.util.SchemaExtractionDefaults
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-jvm-application
 *
 * All-in-one bundle for Ultima Nexus JVM applications. Includes:
 *   - Full Spring Boot native application setup (quality, testing, reports, GraalVM)
 *   - Lombok annotation processing
 *   - Ultima Nexus starter dependency (implementation)
 *   - Ultima Nexus annotation module (compileOnly, on every source set: the annotations are
 *     retained in the class file, so each suite compiling against the main classes needs them)
 *   - Ultima Nexus annotation processor (annotationProcessor)
 *   - Documentation (auto-detected via antora-playbook.yml)
 *   - Schema documentation collection (opt-in generateSchemaDocs task)
 *   - Append-only generated migration versions (feature.migration-lock: migrations.lock,
 *     updateMigrationLock, verifyMigrationLock in check)
 *   - The processor's schema-only pass ahead of protobuf codegen, when the
 *     project applies feature.protobuf-codegen for a gRPC transport
 *
 * The starter and the processor are both selected from the archetype (and,
 * for the classic/entity-only shapes, whether Hibernate support is enabled).
 *
 * Configuration (gradle.properties):
 *   ultimaNexusJvm.archetype=classic-backend  (default)
 *     Supported archetypes:
 *       - classic-backend / classic-fullstack         : Spring MVC + JPA
 *       - performance-backend / performance-fullstack : throughput-tuned, WebFlux + R2DBC + DSL-JSON
 *       - reactive-backend / reactive-fullstack       : WebFlux + R2DBC
 *       - base        : the hexagonal core only, no opinionated wiring
 *       - entity-only : entity generation only (no application layers, no starter)
 *   ultimaNexusJvm.useHibernate=true            (default: true)
 *
 * Override dependencies via version catalog entries:
 *   ultima-nexus-jvm-starter       -> overrides starter (implementation)
 *   ultima-nexus-jvm-annotation    -> overrides annotation (compileOnly)
 *   ultima-nexus-jvm-processor     -> overrides processor (annotationProcessor)
 *
 * Usage (minimal — no dependencies block needed):
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-jvm-application")
 * }
 * ```
 */
plugins {
    id("dev.daymor.ultimanexus.jvm.gradle.bundle.spring-boot-native-complete-application")
    id("dev.daymor.ultimanexus.jvm.gradle.bundle.lombok")
    id("dev.daymor.ultimanexus.jvm.gradle.feature.mapstruct-spring")
    id("dev.daymor.ultimanexus.jvm.gradle.feature.schema-docs")
}

if (file("antora-playbook.yml").exists()) {
    apply(plugin = PluginIds.Bundle.DOCUMENTATION)
}

val archetype = project.findPropertyOrNull(PropertyKeys.UltimaNexusJvm.ARCHETYPE)
    ?: Defaults.UltimaNexusJvm.DEFAULT_ARCHETYPE
val useHibernate = project.findPropertyOrNull(PropertyKeys.UltimaNexusJvm.USE_HIBERNATE)
    ?.toBoolean() ?: Defaults.UltimaNexusJvm.DEFAULT_USE_HIBERNATE

require(archetype in Archetype.SUPPORTED) {
    "Unknown ${PropertyKeys.UltimaNexusJvm.ARCHETYPE}: '$archetype'. " +
        "Supported archetypes: ${Archetype.SUPPORTED.joinToString()}"
}

if (archetype != Archetype.ENTITY_ONLY) {
    apply(plugin = PluginIds.Feature.MIGRATION_LOCK)
}

val persistence =
    Defaults.UltimaNexusJvm.persistenceFor(
        archetype,
        project.findPropertyOrNull(PropertyKeys.UltimaNexusJvm.PERSISTENCE)
    )

persistence?.let { backend ->
    tasks.named<JavaCompile>("compileJava") {
        options.compilerArgs.add(
            "-A${Defaults.UltimaNexusJvm.DEFAULT_PERSISTENCE_PROCESSOR_OPTION}=$backend"
        )
    }
}

val needsJooq = persistence == "jooq"

if (archetype in Archetype.FULLSTACK) {
    if (needsJooq) {
        apply(plugin = PluginIds.Bundle.ULTIMA_NEXUS_JVM_APPLICATION_WITH_JOOQ)
    } else {
        apply(plugin = PluginIds.Bundle.ULTIMA_NEXUS_FRONTEND_VAADIN)
        apply(plugin = PluginIds.Bundle.ULTIMA_NEXUS_FRONTEND_HTMX)
    }
}

if (Archetype.PERFORMANCE.contains(archetype) || needsJooq) {
    apply(plugin = PluginIds.Feature.DSLJSON_CODEGEN)
}

if (needsJooq) {
    apply(plugin = PluginIds.Feature.JOOQ_CODEGEN)
    SchemaExtractionDefaults.applyTo(
        extensions.getByName("jooqCodegenConfig"),
        Defaults.UltimaNexusJvm.SCHEMA_PHASE_PROCESSOR_OPTION
    )
    val jooqBasePackage = JooqSchemaDefaults.basePackageOf(extensions.getByName("jooqCodegenConfig"))
    tasks.named<JavaCompile>("compileJava") {
        options.compilerArgumentProviders.add(
            ProcessorOptionArgumentProvider(
                Defaults.UltimaNexusJvm.JOOQ_TABLES_PACKAGE_PROCESSOR_OPTION,
                jooqBasePackage
            )
        )
    }
}

pluginManager.withPlugin(PluginIds.Feature.PROTOBUF_CODEGEN) {
    SchemaExtractionDefaults.applyTo(
        extensions.getByName("protobufCodegenConfig"),
        Defaults.UltimaNexusJvm.SCHEMA_PHASE_PROCESSOR_OPTION
    )
}

project.findPropertyOrNull(PropertyKeys.Multiplatform.CLIENT_PROJECT)?.let { clientProjectPath ->
    val clientProjectDirectory = ProjectLayout.directoryOf(project, clientProjectPath)
        ?: throw GradleException(
            "${PropertyKeys.Multiplatform.CLIENT_PROJECT}=$clientProjectPath names no project of this build."
        )
    KmpClientSources.expose(
        project,
        tasks.named<JavaCompile>("compileJava"),
        KmpProcessorOptions(
            Defaults.UltimaNexusJvm.KMP_OUTPUT_PROCESSOR_OPTION,
            Defaults.UltimaNexusJvm.KMP_SCAFFOLD_PROCESSOR_OPTION
        ),
        File(
            File(project.isolated.rootProject.projectDirectory.asFile, clientProjectDirectory),
            Defaults.UltimaNexusJvm.KMP_SCAFFOLD_SOURCE_SET_PATH
        )
    )
}

plugins.withId(PluginIds.Check.DEPENDENCIES) {
    AnnotationDrivenDependencyAdvice.apply(
        extensions.findByName("dependencyAnalysis"),
        listOf(
            "org.assertj:assertj-core",
            "org.mapstruct:mapstruct",
        ),
        listOf("org.mapstruct:mapstruct"),
        listOf(
            "org.projectlombok:lombok",
            "org.mapstruct:mapstruct-processor",
            "dev.daymor.ultimanexus.jvm:processor-java",
            "dev.daymor.ultimanexus.jvm:processor-java-hibernate",
            "dev.daymor.ultimanexus.jvm:processor-java-spring-hibernate",
            "dev.daymor.ultimanexus.jvm:processor-java-spring-application",
        ),
    )
    AnnotationDrivenDependencyAdvice.excludeIncorrectConfiguration(
        extensions.findByName("dependencyAnalysis"),
        listOf("org.springframework.security:spring-security-web"),
    )
}

val libs = getLibsCatalogOrNull(project)

val starterDep = libs?.let { getLibraryOrNull(it, CatalogLibrary.STARTER) }
val annotationDep = libs?.let { getLibraryOrNull(it, CatalogLibrary.ANNOTATION) }
val processorDep = libs?.let { getLibraryOrNull(it, CatalogLibrary.PROCESSOR) }

fun resolveProcessorFallback(archetype: String, hibernate: Boolean): String =
    when (archetype) {
        in Archetype.REACTIVE -> Fallbacks.ULTIMA_NEXUS_JVM_PROCESSOR_SPRING_APPLICATION
        Archetype.ENTITY_ONLY -> if (hibernate) {
            Fallbacks.ULTIMA_NEXUS_JVM_PROCESSOR_JAVA_HIBERNATE
        } else {
            Fallbacks.ULTIMA_NEXUS_JVM_PROCESSOR_JAVA
        }
        else -> if (hibernate) {
            Fallbacks.ULTIMA_NEXUS_JVM_PROCESSOR_SPRING_HIBERNATE
        } else {
            Fallbacks.ULTIMA_NEXUS_JVM_PROCESSOR_SPRING_APPLICATION
        }
    }

fun resolvePersistenceStarter(archetype: String, backend: String?): String? =
    when {
        backend == null || backend == Defaults.UltimaNexusJvm.defaultPersistenceFor(archetype) -> null
        backend == "jooq" -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_PERSISTENCE_JOOQ
        backend == "jdbc" -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_PERSISTENCE_JDBC
        else -> null
    }

fun resolveStarterFallback(archetype: String): String? =
    when (archetype) {
        Archetype.CLASSIC_BACKEND -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_CLASSIC_BACKEND
        Archetype.CLASSIC_FULLSTACK -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_CLASSIC_FULLSTACK
        Archetype.PERFORMANCE_BACKEND -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_PERFORMANCE_BACKEND
        Archetype.PERFORMANCE_FULLSTACK -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_PERFORMANCE_FULLSTACK
        Archetype.REACTIVE_BACKEND -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_REACTIVE_BACKEND
        Archetype.REACTIVE_FULLSTACK -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_REACTIVE_FULLSTACK
        Archetype.BASE -> Fallbacks.ULTIMA_NEXUS_JVM_STARTER_BASE
        else -> null
    }

dependencies {
    if (starterDep != null) {
        add(DependencyScope.IMPLEMENTATION, starterDep)
    } else {
        val starterFallback = resolveStarterFallback(archetype)
        if (starterFallback != null) {
            add(DependencyScope.IMPLEMENTATION, starterFallback)
        }
    }

    resolvePersistenceStarter(archetype, persistence)?.let { persistenceStarter ->
        add(DependencyScope.IMPLEMENTATION, persistenceStarter)
    }

    if (processorDep != null) {
        add(DependencyScope.ANNOTATION_PROCESSOR, processorDep)
    } else {
        add(
            DependencyScope.ANNOTATION_PROCESSOR,
            resolveProcessorFallback(archetype, useHibernate)
        )
    }
}

CompileOnlyAnnotations.addTo(
    project,
    annotationDep ?: Fallbacks.ULTIMA_NEXUS_JVM_ANNOTATION,
    DependencyScope.COMPILE_ONLY
)
