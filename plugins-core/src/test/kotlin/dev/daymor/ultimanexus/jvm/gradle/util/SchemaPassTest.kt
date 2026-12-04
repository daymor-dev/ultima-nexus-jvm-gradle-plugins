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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.io.File
import javax.tools.Diagnostic
import javax.tools.ToolProvider

/**
 * Drives the schema pass with the real javac of the test JVM and a real annotation processor compiled per test, so
 * the codes the rule matches are the codes javac actually reports.
 */
class SchemaPassTest {

    @TempDir
    lateinit var tempDir: File

    private lateinit var processorPath: File

    private val classes get() = File(tempDir, "classes")

    private val protoDirectory get() = File(classes, "proto")

    private val sqlDirectory get() = File(classes, "META-INF/db")

    private val proto get() = ExpectedSchema(protoDirectory, "proto", ".proto contract")

    private val sql get() = ExpectedSchema(sqlDirectory, "sql", "SQL schema")

    private val diagnosticsFile get() = File(tempDir, "javac-diagnostics.txt")

    @BeforeEach
    fun compileProcessor() {
        processorPath = File(tempDir, "processor")
        val source = File(tempDir, "processor-src/demo/ProtoEmitter.java")
        source.parentFile.mkdirs()
        source.writeText(PROCESSOR_SOURCE)
        val exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", processorPath.path, source.path)
        check(exit == 0) { "the test processor does not compile" }
        File(processorPath, "META-INF/services/javax.annotation.processing.Processor")
            .apply { parentFile.mkdirs() }
            .writeText("demo.ProtoEmitter")
    }

    private fun pass(mode: String, vararg sources: Pair<String, String>): SchemaPassResult {
        val files = sources.map { (path, content) ->
            File(tempDir, "src/$path").apply {
                parentFile.mkdirs()
                writeText(content)
            }
        }
        classes.mkdirs()
        val options = listOf(
            "-proc:only",
            "-classpath", "",
            "-processorpath", processorPath.path,
            "-d", classes.path,
            "-s", File(tempDir, "generated").apply { mkdirs() }.path,
            "-Ademo.mode=$mode",
        )
        return SchemaPass.compile(options, files, Charsets.UTF_8)
    }

    private fun verdict(result: SchemaPassResult, expected: ExpectedSchema = proto): String? =
        SchemaPass.verdict(result, expected, diagnosticsFile)

    @Nested
    inner class Tolerated {

        @Test
        fun `a hand-written class referencing a type only the full build generates`() {
            val result = pass("emit", "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY)

            assertThat(result.diagnostics.map { it.code }).contains("compiler.err.cant.resolve.location")
            assertThat(verdict(result)).isNull()
        }

        @Test
        fun `an import from a package only the full build generates`() {
            val result = pass("emit", "demo/Imports.java" to IMPORT_FROM_GENERATED_PACKAGE)

            assertThat(result.diagnostics.map { it.code }).contains("compiler.err.doesnt.exist")
            assertThat(verdict(result)).isNull()
        }

        @Test
        fun `still lets the processor emit the contract`() {
            pass("emit", "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY)

            assertThat(File(protoDirectory, "Demo.proto")).exists()
        }

        @Test
        fun `a schema of another kind, found anywhere below the schema directory`() {
            val result = pass("emit-sql", "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY)

            assertThat(File(sqlDirectory, "migration/V1__init.sql")).exists()
            assertThat(verdict(result, sql)).isNull()
        }

        @Test
        fun `a clean pass`() {
            val result = pass("emit", "demo/App.java" to "package demo;\n\npublic class App {\n}\n")

            assertThat(result.success).isTrue()
            assertThat(verdict(result)).isNull()
        }
    }

    @Nested
    inner class Failing {

        @Test
        fun `a syntax error`() {
            val result = pass("emit", "demo/App.java" to "package demo;\n\npublic class App {\n")

            assertThat(verdict(result))
                .contains("1 compile error(s) not caused by a type the pass does not generate")
                .contains("App.java")
                .contains(diagnosticsFile.path)
        }

        @Test
        fun `a genuine error beside tolerated ones`() {
            val result = pass(
                "emit",
                "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY,
                "demo/Broken.java" to "package demo;\n\npublic class Broken {\n",
            )

            assertThat(verdict(result)).contains("1 compile error(s)").contains("Broken.java")
        }

        @Test
        fun `an error the processor reports`() {
            val result = pass("report", "demo/App.java" to "package demo;\n\npublic class App {\n}\n")

            assertThat(result.diagnostics.map { it.code }).contains("compiler.err.proc.messager")
            assertThat(verdict(result)).contains("schema rejected")
        }

        @Test
        fun `a processor that throws`() {
            assertThatThrownBy { pass("throw", "demo/App.java" to "package demo;\n\npublic class App {\n}\n") }
                .isInstanceOf(SchemaPassException::class.java)
                .hasMessageContaining("The annotation processor failed during the schema pass")
                .hasMessageContaining("processor crashed")
        }

        @Test
        fun `a processor that throws after writing part of the contract`() {
            assertThatThrownBy {
                pass("emit-then-throw", "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY)
            }.isInstanceOf(SchemaPassException::class.java)
        }

        @Test
        fun `a pass that emits no contract`() {
            val result = pass("silent", "demo/NoteDigestJob.java" to JOB_USING_GENERATED_REPOSITORY)

            assertThat(verdict(result))
                .contains("emitted no .proto file under $protoDirectory")
                .contains("The pass tolerated 2 unresolved-symbol error(s)")
        }

        @Test
        fun `a pass that emits a schema of the wrong kind`() {
            val result = pass("emit", "demo/App.java" to "package demo;\n\npublic class App {\n}\n")

            assertThat(verdict(result, sql))
                .contains("emitted no .sql file under $sqlDirectory")
                .contains("annotation processor emits the SQL schema")
                .contains("where it writes the SQL schema")
        }

        @Test
        fun `a pass whose schema directory does not exist`() {
            val result = pass("silent", "demo/App.java" to "package demo;\n\npublic class App {\n}\n")

            assertThat(verdict(result, sql)).contains("emitted no .sql file under $sqlDirectory")
        }

        @Test
        fun `a failed compile that reported no error`() {
            val result = SchemaPassResult(success = false, diagnostics = emptyList())

            assertThat(verdict(result)).contains("failed without reporting a compile error")
        }
    }

    @Nested
    inner class Rule {

        @ParameterizedTest
        @CsvSource(
            "ERROR, compiler.err.cant.resolve, true",
            "ERROR, compiler.err.cant.resolve.location, true",
            "ERROR, compiler.err.cant.resolve.location.args, true",
            "ERROR, compiler.err.doesnt.exist, true",
            "ERROR, compiler.err.premature.eof, false",
            "ERROR, compiler.err.proc.messager, false",
            "ERROR, compiler.err.duplicate.class, false",
            "ERROR, compiler.err.cant.resolveX, false",
            "WARNING, compiler.warn.proc.messager, false",
        )
        fun `tolerates only unresolved symbols and packages`(kind: Diagnostic.Kind, code: String, tolerated: Boolean) {
            assertThat(SchemaPass.isTolerated(SchemaPassDiagnostic(kind, code, "message"))).isEqualTo(tolerated)
        }
    }

    @Test
    fun `describes every diagnostic with its kind and code`() {
        val result = SchemaPassResult(
            success = false,
            diagnostics = listOf(
                SchemaPassDiagnostic(Diagnostic.Kind.ERROR, "compiler.err.doesnt.exist", "A.java:1: error: gone"),
                SchemaPassDiagnostic(Diagnostic.Kind.WARNING, "compiler.warn.x", "B.java:2: warning: hm"),
            ),
        )

        assertThat(SchemaPass.describe(result)).isEqualTo(
            "ERROR [compiler.err.doesnt.exist] A.java:1: error: gone\n" +
                "WARNING [compiler.warn.x] B.java:2: warning: hm\n"
        )
    }

    private companion object {
        val JOB_USING_GENERATED_REPOSITORY =
            """
            package demo;

            public class NoteDigestJob {

                private final NoteRepository repository;

                NoteDigestJob(NoteRepository repository) {
                    this.repository = repository;
                }
            }
            """.trimIndent()

        val IMPORT_FROM_GENERATED_PACKAGE =
            """
            package demo;

            import demo.persistence.NoteRepository;

            public class Imports {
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

            public final class ProtoEmitter extends AbstractProcessor {

                private boolean done;

                @Override
                public Set<String> getSupportedAnnotationTypes() {
                    return Set.of("*");
                }

                @Override
                public Set<String> getSupportedOptions() {
                    return Set.of("demo.mode");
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
                    String mode = processingEnv.getOptions().get("demo.mode");
                    switch (mode) {
                        case "silent" -> { }
                        case "report" -> processingEnv.getMessager()
                                .printMessage(Diagnostic.Kind.ERROR, "schema rejected");
                        case "throw" -> throw new IllegalStateException("processor crashed");
                        case "emit-sql" -> write("META-INF/db/migration/V1__init.sql", "create table note (id uuid);\n");
                        case "emit-then-throw" -> {
                            emit();
                            throw new IllegalStateException("processor crashed after the contract");
                        }
                        default -> emit();
                    }
                    return false;
                }

                private void emit() {
                    write("proto/Demo.proto", "syntax = \"proto3\";\n");
                }

                private void write(String path, String content) {
                    try (Writer writer = processingEnv.getFiler()
                            .createResource(StandardLocation.CLASS_OUTPUT, "", path)
                            .openWriter()) {
                        writer.write(content);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            }
            """.trimIndent()
    }
}
