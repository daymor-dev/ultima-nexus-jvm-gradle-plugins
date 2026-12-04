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

import java.io.File
import java.io.StringWriter
import java.nio.charset.Charset
import javax.tools.Diagnostic
import javax.tools.DiagnosticListener
import javax.tools.JavaFileObject
import javax.tools.ToolProvider

/**
 * One diagnostic of the schema pass: its severity, javac's stable diagnostic
 * key (for example `compiler.err.cant.resolve.location`) and the message as
 * javac renders it for a reader.
 */
data class SchemaPassDiagnostic(val kind: Diagnostic.Kind, val code: String, val rendered: String) {

    /** The entry this diagnostic contributes to the diagnostics file. */
    fun describe(): String = "$kind [$code] $rendered"
}

/** What javac reported for one schema pass. */
data class SchemaPassResult(val success: Boolean, val diagnostics: List<SchemaPassDiagnostic>)

/** Raised when the schema pass cannot run or its annotation processor throws. */
class SchemaPassException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * What a schema pass must emit: at least one file with [extension] (without
 * the dot) anywhere below [directory]. [name] says what those files are, for
 * example `.proto contract` or `SQL schema`, and is used in failure messages.
 */
data class ExpectedSchema(val directory: File, val extension: String, val name: String)

/**
 * The schema-only `javac -proc:only` pass behind `extractProtoSchema` and
 * `extractJooqSchema`, and the rule deciding which of its compile errors are
 * expected.
 *
 * The pass runs the project's annotation processor in a phase that emits a
 * schema (a `.proto` contract, the SQL migrations jOOQ generates its tables
 * from) and deliberately generates nothing else, so hand-written
 * sources that reference a type the full build generates (a repository, a
 * mapper) do not resolve here. Those errors are expected; any other error is
 * a genuine failure of the pass.
 *
 * javac is driven through the `javax.tools` API rather than its command line:
 * a [DiagnosticListener] sees every diagnostic with its locale-independent
 * [Diagnostic.getCode], and a processor that throws surfaces as an exception
 * from the compilation task. The command line offers neither: with its output
 * redirected it drops a processor's stack trace, and a build that tolerates
 * its exit status cannot tell a crash from an expected error.
 */
object SchemaPass {

    /** javac's "cannot find symbol" family: `compiler.err.cant.resolve` and its `.location` / `.args` variants. */
    private const val CANNOT_FIND_SYMBOL = "compiler.err.cant.resolve"

    /** javac's "package ... does not exist", reported for an import of a package only the full build generates. */
    private const val PACKAGE_DOES_NOT_EXIST = "compiler.err.doesnt.exist"

    /**
     * Whether a diagnostic is an error this pass expects: a symbol or package
     * that does not resolve because the schema phase withholds the generated
     * stack. Every other error -- a syntax error, an error the processor
     * reports, a duplicate or cyclic type -- is genuine. Under `-proc:only`
     * javac never attributes method bodies, so a type error in hand-written
     * code is reported by the normal compile, not here.
     *
     * The rule cannot tell a type the full build generates from a mistyped
     * one: both are equally absent from this pass. It does not have to: the
     * normal compile resolves the same sources against the generated stack and
     * fails on a symbol that is still missing.
     */
    fun isTolerated(diagnostic: SchemaPassDiagnostic): Boolean =
        diagnostic.kind == Diagnostic.Kind.ERROR &&
            (diagnostic.code == PACKAGE_DOES_NOT_EXIST ||
                diagnostic.code == CANNOT_FIND_SYMBOL ||
                diagnostic.code.startsWith("$CANNOT_FIND_SYMBOL."))

    /**
     * Compiles [sources] with the running JDK's compiler and [options], which
     * carry `-proc:only` and the paths. Diagnostics are collected, never
     * printed; a processor that throws raises [SchemaPassException].
     */
    fun compile(options: List<String>, sources: List<File>, encoding: Charset): SchemaPassResult {
        val compiler = ToolProvider.getSystemJavaCompiler()
            ?: throw SchemaPassException(
                "The schema pass needs a JDK, but the Java runtime ${System.getProperty("java.home")} has no compiler."
            )
        val diagnostics = mutableListOf<SchemaPassDiagnostic>()
        val listener = DiagnosticListener<JavaFileObject> { diagnostic ->
            diagnostics += SchemaPassDiagnostic(diagnostic.kind, diagnostic.code.orEmpty(), diagnostic.toString())
        }
        val additionalOutput = StringWriter()
        val success = compiler.getStandardFileManager(listener, null, encoding).use { fileManager ->
            val units = fileManager.getJavaFileObjectsFromFiles(sources)
            val task = compiler.getTask(additionalOutput, fileManager, listener, options, null, units)
            try {
                task.call()
            } catch (failure: RuntimeException) {
                val cause = failure.cause ?: failure
                val output = additionalOutput.toString().trim()
                throw SchemaPassException(
                    "The annotation processor failed during the schema pass: $cause" +
                        if (output.isEmpty()) "" else "\n$output",
                    cause
                )
            }
        }
        return SchemaPassResult(success, diagnostics)
    }

    /**
     * Judges a finished pass: `null` when it extracted the [expected] schema,
     * otherwise the message the build fails with. [diagnosticsFile] is named
     * in every message so a reader finds all diagnostics of the pass.
     */
    fun verdict(result: SchemaPassResult, expected: ExpectedSchema, diagnosticsFile: File): String? {
        val genuine = result.diagnostics.filter { it.kind == Diagnostic.Kind.ERROR && !isTolerated(it) }
        val tolerated = result.diagnostics.count(::isTolerated)
        return when {
            genuine.isNotEmpty() ->
                "The schema pass failed with ${genuine.size} compile error(s) not caused by a type the pass " +
                    "does not generate:\n" +
                    genuine.joinToString("\n") { it.rendered } +
                    "\nAll diagnostics of the pass: $diagnosticsFile"

            !result.success && tolerated == 0 ->
                "The schema pass failed without reporting a compile error. " +
                    "All diagnostics of the pass: $diagnosticsFile"

            !containsSchema(expected) ->
                "The schema pass emitted no .${expected.extension} file under ${expected.directory}, although " +
                    "schemaFromAnnotationProcessor says this project's annotation processor emits the " +
                    "${expected.name}. Check that the processor is on the annotationProcessor configuration, that " +
                    "schemaProcessorOption selects its schema-only pass and that schemaResourcePath names where " +
                    "it writes the ${expected.name}. " +
                    (if (tolerated > 0) "The pass tolerated $tolerated unresolved-symbol error(s). " else "") +
                    "All diagnostics of the pass: $diagnosticsFile"

            else -> null
        }
    }

    /** The diagnostics file content: one entry per diagnostic, in the order javac reported them. */
    fun describe(result: SchemaPassResult): String =
        result.diagnostics.joinToString(separator = "") { it.describe() + "\n" }

    private fun containsSchema(expected: ExpectedSchema): Boolean =
        expected.directory.isDirectory &&
            expected.directory.walkTopDown().any { it.isFile && it.extension == expected.extension }
}
