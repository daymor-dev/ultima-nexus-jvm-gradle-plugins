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

import com.google.protobuf.gradle.ProtobufExtension
import com.google.protobuf.gradle.id
import dev.daymor.ultimanexus.jvm.gradle.util.EnabledWhen
import dev.daymor.ultimanexus.jvm.gradle.util.ExtractSchemaTask
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.api.plugins.quality.Pmd
import org.gradle.jvm.toolchain.JavaToolchainService

/**
 * Compiles `.proto` files into protobuf message classes and gRPC service
 * stubs, wiring the generated sources onto the main source set ahead of
 * `compileJava`.
 *
 * This is a self-contained convention plugin: it has no dependency on any
 * particular framework, annotation processor, or fixed schema location.
 * Point it at any directory of `.proto` files and it generates the
 * messages and — unless disabled — the gRPC stubs. On top of the bare
 * `com.google.protobuf` plugin it adds a single-property `protoDir`,
 * pinned tool versions, and exclusion of the generated sources from the
 * quality checks, which no hand-written rule set should be applied to.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.protobuf-codegen")
 * }
 *
 * protobufCodegenConfig {
 *     protoDir = "src/main/proto"
 *     grpc = true
 * }
 * ```
 *
 * A consumer whose `.proto` is itself emitted at build time by its own
 * annotation processor sets `schemaFromAnnotationProcessor`, and the plugin
 * runs that two-phase build itself:
 *
 * ```kotlin
 * protobufCodegenConfig {
 *     schemaFromAnnotationProcessor = true
 *     // Optional — the processor option that selects its schema-only pass:
 *     schemaProcessorOption = "com.example.phase=schema"
 * }
 * ```
 *
 * An `extractProtoSchema` task runs the processor with `-proc:only` over the
 * hand-written sources into its own output directory, that directory becomes
 * a proto source directory, and the normal compile then builds against the
 * generated stubs. `protoDir` is defaulted to the extraction output, so a
 * consumer using this mode does not set it at all.
 *
 * Hand-written sources may reference types the processor generates only in the
 * full build (a repository, a mapper). The schema pass does not generate them,
 * so javac reports those symbols as unresolved; such errors are expected and
 * written to `build/generated-proto-schema/javac-diagnostics.txt` (logged at
 * `--info`). Any other compile error, a processor that throws, or a pass that
 * emits no `.proto` fails the build.
 */

plugins {
    java
}

abstract class ProtobufCodegenConfigExtension {
    abstract val protoDir: Property<String>

    abstract val grpc: Property<Boolean>

    abstract val protocVersion: Property<String>

    abstract val grpcVersion: Property<String>

    /**
     * Whether the `.proto` contract is emitted by this project's own
     * annotation processor, requiring a schema-extraction pass before codegen.
     */
    abstract val schemaFromAnnotationProcessor: Property<Boolean>

    /**
     * The `-A` processor option selecting the processor's schema-only pass,
     * as `name=value` without the `-A` prefix. Ignored unless
     * [schemaFromAnnotationProcessor] is set.
     */
    abstract val schemaProcessorOption: Property<String>

    /**
     * The subdirectory of the extraction output holding the emitted `.proto`
     * files. Ignored unless [schemaFromAnnotationProcessor] is set.
     */
    abstract val schemaResourcePath: Property<String>

    /**
     * The hand-written sources the extraction pass hands to the processor.
     * Ignored unless [schemaFromAnnotationProcessor] is set.
     */
    abstract val schemaSources: ConfigurableFileCollection
}

val config = extensions.create<ProtobufCodegenConfigExtension>("protobufCodegenConfig")
config.grpc.convention(true)
config.protocVersion.convention("4.34.2")
config.grpcVersion.convention("1.80.0")
config.schemaFromAnnotationProcessor.convention(false)
config.schemaResourcePath.convention("classes/proto")
config.schemaSources.convention(layout.projectDirectory.dir("src/main/java"))

val schemaExtractionDir = layout.buildDirectory.dir("generated-proto-schema")

config.protoDir.convention(
    config.schemaFromAnnotationProcessor.map { fromProcessor ->
        if (fromProcessor) {
            schemaExtractionDir.get().asFile.path + "/" + config.schemaResourcePath.get()
        } else {
            layout.projectDirectory.dir("src/main/proto").asFile.path
        }
    }
)

afterEvaluate {
    configure<ProtobufExtension> {
        protoc { artifact = "com.google.protobuf:protoc:${config.protocVersion.get()}" }

        if (config.grpc.get()) {
            plugins {
                id("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:${config.grpcVersion.get()}" }
            }
            generateProtoTasks {
                all().configureEach {
                    plugins { id("grpc") }
                }
            }
        }
    }
}

apply(plugin = "com.google.protobuf")

val projectJavaLauncher =
    extensions.getByType<JavaToolchainService>().launcherFor(extensions.getByType<JavaPluginExtension>().toolchain)

val extractProtoSchema =
    tasks.register<ExtractSchemaTask>("extractProtoSchema") {
        group = "build"
        description = "Runs the annotation processor in its schema-only pass so protoc has a contract to compile."

        sources.from(config.schemaSources.asFileTree.matching { include("**/*.java") })
        classpath.from(configurations.named("compileClasspath"))
        processorPath.from(configurations.named("annotationProcessor"))
        processorOption.set(config.schemaProcessorOption)
        encoding.convention("UTF-8")
        schemaResourcePath.set(config.schemaResourcePath)
        schemaFileExtension.set("proto")
        schemaName.set(".proto contract")
        javaLauncher.convention(projectJavaLauncher)
        outputDirectory.set(schemaExtractionDir)
        onlyIf(
            "the .proto contract is emitted by this project's annotation processor",
            EnabledWhen(config.schemaFromAnnotationProcessor)
        )
    }

sourceSets.named("main") {
    (extensions.getByName("proto") as SourceDirectorySet).srcDir(config.protoDir)
}

tasks.named("generateProto") { dependsOn(extractProtoSchema) }
tasks.named("processProtoResources") { dependsOn(extractProtoSchema) }

tasks.withType<Checkstyle>().configureEach { exclude("**/proto/**", "**/grpc/**") }
tasks.withType<Pmd>().configureEach { exclude("**/proto/**", "**/grpc/**") }
