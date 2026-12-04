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

package dev.daymor.ultimanexus.jvm.gradle

import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import dev.daymor.ultimanexus.jvm.gradle.test.taskFailed
import dev.daymor.ultimanexus.jvm.gradle.test.taskSkipped
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import dev.daymor.ultimanexus.jvm.gradle.test.taskUpToDate
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ProtobufCodegenPluginTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun consumerWith(config: String, appSource: String = APP_SOURCE): GradleProjectFixture =
        fixture()
            .withSettings(SETTINGS)
            .withSubproject(
                "processor",
                """
                plugins {
                    java
                }
                """.trimIndent()
            )
            .withSourceFile("processor/src/main/java/demo/ProtoEmitter.java", PROCESSOR_SOURCE)
            .withSourceFile(
                "processor/src/main/resources/META-INF/services/javax.annotation.processing.Processor",
                "demo.ProtoEmitter"
            )
            .withSourceFile("src/main/java/demo/App.java", appSource)
            .withBuildScript(
                """
                import org.gradle.api.file.SourceDirectorySet

                plugins {
                    id("$PLUGIN_ID")
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                    annotationProcessor(project(":processor"))
                }

                protobufCodegenConfig {
                    $config
                }

                afterEvaluate {
                    val proto = sourceSets["main"].extensions.getByName("proto") as SourceDirectorySet
                    println("protoSrcDirs=" + proto.srcDirs.joinToString { it.invariantSeparatorsPath })
                    configurations
                        .matching { it.name.startsWith("protobufToolsLocator") }
                        .flatMap { it.dependencies }
                        .forEach { println("tool=" + it.group + ":" + it.name + ":" + it.version) }
                }
                """.trimIndent()
            )

    @Nested
    inner class SchemaExtraction {

        @Test
        fun `extracts the processor-emitted proto into the extraction output`() {
            consumerWith(FROM_PROCESSOR_CONFIG)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, "build/generated-proto-schema/classes/proto/Demo.proto")).exists()
        }

        @Test
        fun `passes the schema processor option to the processor`() {
            consumerWith(FROM_PROCESSOR_CONFIG)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, "build/generated-proto-schema/classes/proto/Demo.proto"))
                .content()
                .contains("phase: schema")
        }

        @Test
        fun `writes no class files`() {
            consumerWith(FROM_PROCESSOR_CONFIG)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, "build/generated-proto-schema/classes/demo/App.class")).doesNotExist()
        }

        @Test
        fun `fails the build on a compile error that is not an unresolved symbol`() {
            consumerWith(FROM_PROCESSOR_CONFIG, appSource = "package demo;\n\npublic class App {\n")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output)
                .contains("The schema pass failed with 1 compile error(s)")
                .contains("not caused by a type the pass does not generate")
                .contains("App.java")
        }

        @Test
        fun `tolerates a hand-written source that uses a type only the full build generates`() {
            consumerWith(FROM_PROCESSOR_CONFIG, appSource = APP_USING_GENERATED_REPOSITORY)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
            assertThat(File(tempDir, "build/generated-proto-schema/classes/proto/Demo.proto")).exists()
        }

        @Test
        fun `writes the tolerated errors to the diagnostics file`() {
            consumerWith(FROM_PROCESSOR_CONFIG, appSource = APP_USING_GENERATED_REPOSITORY)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, DIAGNOSTICS_FILE))
                .content()
                .contains("[compiler.err.cant.resolve.location]")
                .contains("NoteRepository")
        }

        @Test
        fun `keeps the tolerated errors out of the default output and shows them at info`() {
            consumerWith(FROM_PROCESSOR_CONFIG, appSource = APP_USING_GENERATED_REPOSITORY)

            val quiet = fixture().build(EXTRACT_TASK)
            val info = fixture().build(EXTRACT_TASK, "--rerun-tasks", "--info")

            assertThat(quiet.output).doesNotContain("NoteRepository")
            assertThat(info.output)
                .contains(":$EXTRACT_TASK tolerated diagnostics of the schema pass")
                .contains("NoteRepository")
        }

        @Test
        fun `leaves a symbol nothing generates to fail the normal compile`() {
            consumerWith(FROM_PROCESSOR_CONFIG, appSource = APP_USING_GENERATED_REPOSITORY)

            val result = fixture().buildAndFail(EXTRACT_TASK, "compileJava", "-x", "generateProto")

            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
            assertThat(result.taskFailed(":compileJava")).isTrue()
        }

        @Test
        fun `fails the build when the processor emits no contract`() {
            consumerWith("schemaFromAnnotationProcessor = true; schemaProcessorOption = \"demo.phase=silent\"")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output).contains("The schema pass emitted no .proto file under")
        }

        @Test
        fun `is skipped when the contract is hand-written`() {
            consumerWith("grpc = true")

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSkipped(":$EXTRACT_TASK")).isTrue()
        }

        @Test
        fun `runs ahead of the protobuf codegen`() {
            consumerWith(FROM_PROCESSOR_CONFIG)

            val result = fixture().build("generateProto", "--dry-run")

            assertThat(result.output).containsSubsequence(":$EXTRACT_TASK SKIPPED", ":generateProto SKIPPED")
        }

        @Test
        fun `is reused from the configuration cache`() {
            consumerWith(FROM_PROCESSOR_CONFIG)
            fixture().build(EXTRACT_TASK, CONFIGURATION_CACHE)

            val result = fixture().build(EXTRACT_TASK, CONFIGURATION_CACHE)

            assertThat(result.output).contains("Configuration cache entry reused.")
        }

        @Test
        fun `is up to date when nothing changed`() {
            consumerWith(FROM_PROCESSOR_CONFIG)
            fixture().build(EXTRACT_TASK)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskUpToDate(":$EXTRACT_TASK")).isTrue()
        }
    }

    @Nested
    inner class ProtoSourceDirectory {

        @Test
        fun `defaults to the extraction output when the contract is emitted by the processor`() {
            consumerWith(FROM_PROCESSOR_CONFIG)

            val result = fixture().help()

            assertThat(result.output).contains("build/generated-proto-schema/classes/proto")
        }

        @Test
        fun `defaults to src main proto when the contract is hand-written`() {
            consumerWith("grpc = true")

            val result = fixture().help()

            assertThat(result.output)
                .contains("src/main/proto")
                .doesNotContain("generated-proto-schema")
        }

        @Test
        fun `honours an explicit proto directory`() {
            consumerWith("protoDir = \"contracts\"")

            val result = fixture().help()

            assertThat(result.output).contains("/contracts")
        }
    }

    @Nested
    inner class ToolVersions {

        @Test
        fun `uses the grpc version the build script sets after the plugin is applied`() {
            consumerWith("grpcVersion = \"1.81.0\"")

            val result = fixture().help()

            assertThat(result.output).contains("tool=io.grpc:protoc-gen-grpc-java:1.81.0")
        }

        @Test
        fun `uses the protoc version the build script sets after the plugin is applied`() {
            consumerWith("protocVersion = \"4.34.1\"")

            val result = fixture().help()

            assertThat(result.output).contains("tool=com.google.protobuf:protoc:4.34.1")
        }

        @Test
        fun `registers no grpc plugin when grpc is disabled`() {
            consumerWith("grpc = false")

            val result = fixture().help()

            assertThat(result.output).doesNotContain("protoc-gen-grpc-java")
        }
    }

    @Test
    fun `plugin applies successfully`() {
        consumerWith("grpc = true")

        val result = fixture().help()

        assertThat(result.taskSucceeded(":help")).isTrue()
    }

    private companion object {
        const val PLUGIN_ID = "dev.daymor.ultimanexus.jvm.gradle.feature.protobuf-codegen"

        const val EXTRACT_TASK = "extractProtoSchema"

        const val CONFIGURATION_CACHE = "--configuration-cache"

        const val DIAGNOSTICS_FILE = "build/generated-proto-schema/javac-diagnostics.txt"

        const val FROM_PROCESSOR_CONFIG =
            "schemaFromAnnotationProcessor = true; schemaProcessorOption = \"demo.phase=schema\""

        val SETTINGS =
            """
            rootProject.name = "consumer"
            include("processor")
            """.trimIndent()

        val APP_SOURCE =
            """
            package demo;

            public class App {
            }
            """.trimIndent()

        val APP_USING_GENERATED_REPOSITORY =
            """
            package demo;

            public class App {

                private final NoteRepository repository;

                App(NoteRepository repository) {
                    this.repository = repository;
                }
            }
            """.trimIndent()

        val PROCESSOR_SOURCE =
            """
            package demo;

            import java.io.IOException;
            import java.io.UncheckedIOException;
            import java.io.Writer;
            import java.util.Set;
            import javax.annotation.processing.AbstractProcessor;
            import javax.annotation.processing.RoundEnvironment;
            import javax.lang.model.SourceVersion;
            import javax.lang.model.element.TypeElement;
            import javax.tools.StandardLocation;

            public final class ProtoEmitter extends AbstractProcessor {

                private boolean written;

                @Override
                public Set<String> getSupportedAnnotationTypes() {
                    return Set.of("*");
                }

                @Override
                public Set<String> getSupportedOptions() {
                    return Set.of("demo.phase");
                }

                @Override
                public SourceVersion getSupportedSourceVersion() {
                    return SourceVersion.latestSupported();
                }

                @Override
                public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                    if (written) {
                        return false;
                    }
                    written = true;
                    String phase = processingEnv.getOptions().getOrDefault("demo.phase", "none");
                    if ("silent".equals(phase)) {
                        return false;
                    }
                    try (Writer writer = processingEnv.getFiler()
                            .createResource(StandardLocation.CLASS_OUTPUT, "", "proto/Demo.proto")
                            .openWriter()) {
                        writer.write("// phase: " + phase + "\nsyntax = \"proto3\";\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    return false;
                }
            }
            """.trimIndent()
    }
}
