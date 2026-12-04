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

import dev.daymor.ultimanexus.jvm.gradle.config.PluginIds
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

/**
 * The `extractJooqSchema` pass of `feature.jooq-codegen`, driven by a real annotation processor that writes a
 * Flyway migration in its schema phase: which compile errors it tolerates, which fail the build, and the output
 * layout jOOQ codegen and the consumers read.
 */
class JooqSchemaExtractionTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun consumerWith(
        phase: String,
        appSource: String = APP_SOURCE,
        schemaFromAnnotationProcessor: Boolean = true,
        extraScript: String = "",
    ): GradleProjectFixture =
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
            .withSourceFile("processor/src/main/java/demo/MigrationEmitter.java", PROCESSOR_SOURCE)
            .withSourceFile(
                "processor/src/main/resources/META-INF/services/javax.annotation.processing.Processor",
                "demo.MigrationEmitter"
            )
            .withSourceFile("src/main/java/demo/App.java", appSource)
            .withBuildScript(
                """
                plugins {
                    id("${PluginIds.Feature.JOOQ_CODEGEN}")
                }

                repositories {
                    mavenCentral()
                }

                dependencies {
                    annotationProcessor(project(":processor"))
                }

                jooqCodegenConfig {
                    basePackage = "demo.jooq"
                    schemaFromAnnotationProcessor = $schemaFromAnnotationProcessor
                    schemaProcessorOption = "demo.phase=$phase"
                }

                $extraScript
                """.trimIndent()
            )

    @Nested
    inner class Extraction {

        @Test
        fun `writes the processor-emitted migration where jOOQ codegen reads it`() {
            consumerWith(MIGRATIONS)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
            assertThat(File(tempDir, MIGRATION)).content().contains("phase: migrations")
        }

        @Test
        fun `writes no class files`() {
            consumerWith(MIGRATIONS)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, "build/generated-jooq-schema/classes/demo/App.class")).doesNotExist()
        }

        @Test
        fun `runs ahead of the jOOQ codegen`() {
            consumerWith(MIGRATIONS)

            val result = fixture().build("jooqCodegen", "--dry-run")

            assertThat(result.output).containsSubsequence(":$EXTRACT_TASK SKIPPED", ":jooqCodegen SKIPPED")
        }

        @Test
        fun `is skipped when the schema is not emitted by the processor`() {
            consumerWith(MIGRATIONS, schemaFromAnnotationProcessor = false)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSkipped(":$EXTRACT_TASK")).isTrue()
        }

        @Test
        fun `is up to date when nothing changed`() {
            consumerWith(MIGRATIONS)
            fixture().build(EXTRACT_TASK)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskUpToDate(":$EXTRACT_TASK")).isTrue()
        }

        @Test
        fun `is reused from the configuration cache`() {
            consumerWith(MIGRATIONS)
            fixture().build(EXTRACT_TASK, CONFIGURATION_CACHE)

            val result = fixture().build(EXTRACT_TASK, CONFIGURATION_CACHE)

            assertThat(result.output).contains("Configuration cache entry reused.")
        }

        @Test
        fun `does not read the tables an earlier codegen generated`() {
            consumerWith(
                MIGRATIONS,
                extraScript =
                    """
                    tasks.named("jooqCodegen").get()
                    afterEvaluate {
                        println("javaSrcDirs=" + sourceSets["main"].java.srcDirs.joinToString { it.invariantSeparatorsPath })
                    }
                    """.trimIndent()
            )
            fixture().withSourceFile("build/generated-sources/jooq/demo/jooq/Tables.java", "package demo.jooq;\n\nclass {\n")

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.output).contains("build/generated-sources/jooq")
            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
        }
    }

    @Nested
    inner class ToleratedErrors {

        @Test
        fun `a hand-written source that uses a type only the full build generates`() {
            consumerWith(MIGRATIONS, appSource = APP_USING_GENERATED_REPOSITORY)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
            assertThat(File(tempDir, MIGRATION)).exists()
        }

        @Test
        fun `an import of the tables jOOQ has not generated yet`() {
            consumerWith(MIGRATIONS, appSource = APP_IMPORTING_GENERATED_TABLES)

            val result = fixture().build(EXTRACT_TASK)

            assertThat(result.taskSucceeded(":$EXTRACT_TASK")).isTrue()
            assertThat(File(tempDir, DIAGNOSTICS_FILE)).content().contains("[compiler.err.doesnt.exist]")
        }

        @Test
        fun `are written to the diagnostics file the consumers read`() {
            consumerWith(MIGRATIONS, appSource = APP_USING_GENERATED_REPOSITORY)

            fixture().build(EXTRACT_TASK)

            assertThat(File(tempDir, DIAGNOSTICS_FILE))
                .content()
                .contains("[compiler.err.cant.resolve.location]")
                .contains("NoteRepository")
        }

        @Test
        fun `stay out of the default output and show at info`() {
            consumerWith(MIGRATIONS, appSource = APP_USING_GENERATED_REPOSITORY)

            val quiet = fixture().build(EXTRACT_TASK)
            val info = fixture().build(EXTRACT_TASK, "--rerun-tasks", "--info")

            assertThat(quiet.output).doesNotContain("NoteRepository")
            assertThat(info.output)
                .contains(":$EXTRACT_TASK tolerated diagnostics of the schema pass")
                .contains("NoteRepository")
        }
    }

    @Nested
    inner class Failures {

        @Test
        fun `a processor that throws fails the build with its cause`() {
            consumerWith("crash")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output)
                .contains("The annotation processor failed during the schema pass")
                .contains("processor crashed")
        }

        @Test
        fun `a processor that throws beside tolerated errors fails the build`() {
            consumerWith("crash", appSource = APP_USING_GENERATED_REPOSITORY)

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output).contains("processor crashed")
        }

        @Test
        fun `a syntax error fails the build`() {
            consumerWith(MIGRATIONS, appSource = "package demo;\n\npublic class App {\n")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output)
                .contains("The schema pass failed with 1 compile error(s)")
                .contains("not caused by a type the pass does not generate")
                .contains("App.java")
        }

        @Test
        fun `an error the processor reports fails the build`() {
            consumerWith("reject")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output).contains("schema rejected")
        }

        @Test
        fun `a pass that emits no SQL fails the build`() {
            consumerWith("silent")

            val result = fixture().buildAndFail(EXTRACT_TASK)

            assertThat(result.taskFailed(":$EXTRACT_TASK")).isTrue()
            assertThat(result.output)
                .contains("The schema pass emitted no .sql file under")
                .contains("generated-jooq-schema")
        }
    }

    private companion object {
        const val EXTRACT_TASK = "extractJooqSchema"

        const val MIGRATIONS = "migrations"

        const val CONFIGURATION_CACHE = "--configuration-cache"

        const val DIAGNOSTICS_FILE = "build/generated-jooq-schema/javac-diagnostics.txt"

        const val MIGRATION = "build/generated-jooq-schema/classes/META-INF/db/migration/V1__note.sql"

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

        val APP_IMPORTING_GENERATED_TABLES =
            """
            package demo;

            import demo.jooq.Tables;

            public class App {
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
            import javax.tools.Diagnostic;
            import javax.tools.StandardLocation;

            public final class MigrationEmitter extends AbstractProcessor {

                private boolean done;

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
                    if (done) {
                        return false;
                    }
                    done = true;
                    String phase = processingEnv.getOptions().getOrDefault("demo.phase", "none");
                    switch (phase) {
                        case "silent" -> { }
                        case "crash" -> throw new IllegalStateException("processor crashed");
                        case "reject" -> processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "schema rejected");
                        default -> emit(phase);
                    }
                    return false;
                }

                private void emit(String phase) {
                    try (Writer writer = processingEnv.getFiler()
                            .createResource(StandardLocation.CLASS_OUTPUT, "", "META-INF/db/migration/V1__note.sql")
                            .openWriter()) {
                        writer.write("-- phase: " + phase + "\ncreate table note (id uuid primary key);\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            }
            """.trimIndent()
    }
}
