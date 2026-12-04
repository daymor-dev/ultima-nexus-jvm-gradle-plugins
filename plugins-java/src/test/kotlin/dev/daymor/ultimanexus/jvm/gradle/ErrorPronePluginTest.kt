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
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The opt-in Error Prone with NullAway. Each test compiles a real Java project with the real compiler (JDK 25,
 * Error Prone and NullAway from Maven Central), so what it proves is what a consumer gets.
 */
class ErrorPronePluginTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private val violating = """
        package example;

        public final class Nullish {
            private Nullish() {
            }

            public static String value() {
                return null;
            }
        }
    """.trimIndent()

    private val rawType = """
        package example;

        import java.util.ArrayList;
        import java.util.List;

        public final class Raw {
            private Raw() {
            }

            @SuppressWarnings("unused")
            public static List<String> make() {
                List raw = new ArrayList<String>();
                return raw;
            }
        }
    """.trimIndent()

    private fun project(
        vararg properties: Pair<String, String>,
        buildScript: String = "",
    ): GradleProjectFixture =
        fixture()
            .withSettings("rootProject.name = \"ep-fixture\"")
            .withBuildScript(
                """
                plugins {
                    id("${PluginIds.Feature.COMPILE_JAVA}")
                }
                repositories { mavenCentral() }
                $buildScript
                """.trimIndent()
            )
            .withProperties(*properties)

    private val on = arrayOf(
        "errorprone.enabled" to "true",
        "errorprone.nullaway.annotatedPackages" to "example",
    )

    @Nested
    inner class OffByDefault {

        @Test
        fun `a NullAway violation builds as before and no Error Prone configuration exists`() {
            project(
                buildScript = """println("errorprone-configuration=" + (configurations.findByName("errorprone") != null))""",
            ).withSourceFile("src/main/java/example/Nullish.java", violating)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(result.output).contains("errorprone-configuration=false").doesNotContain("NullAway")
        }

        @Test
        fun `errorprone enabled=false is the same as not setting it`() {
            project("errorprone.enabled" to "false")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().build("compileJava").taskSucceeded(":compileJava")).isTrue()
        }
    }

    @Nested
    inner class NullAwaySeverity {

        @Test
        fun `at error the violation fails the compilation with the NullAway diagnostic`() {
            project(*on).withSourceFile("src/main/java/example/Nullish.java", violating)

            val result = fixture().buildAndFail("compileJava")

            assertThat(result.output)
                .contains("[NullAway]")
                .contains("returning @Nullable expression from method with @NonNull return type")
        }

        @Test
        fun `error is the default severity`() {
            project(*on).withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().buildAndFail("compileJava").output).contains("error: [NullAway]")
        }

        @Test
        fun `at warn the build succeeds and reports the warning`() {
            project(*on, "errorprone.nullaway.severity" to "warn")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(result.output).contains("warning: [NullAway]")
        }

        @Test
        fun `at off NullAway is not even on the processor path`() {
            project(*on, "errorprone.nullaway.severity" to "off")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(result.output).doesNotContain("NullAway")
        }

        @Test
        fun `code outside the annotated packages is not checked`() {
            project("errorprone.enabled" to "true", "errorprone.nullaway.annotatedPackages" to "other.pkg")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().build("compileJava").taskSucceeded(":compileJava")).isTrue()
        }

        @Test
        fun `only-null-marked checks no code that is not marked`() {
            project("errorprone.enabled" to "true", "errorprone.nullaway.onlyNullMarked" to "true")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().build("compileJava").taskSucceeded(":compileJava")).isTrue()
        }

        @Test
        fun `the extension overrides the properties`() {
            project(
                *on,
                buildScript = """errorProneConfig { nullAwaySeverity.set("warn") }""",
            ).withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().build("compileJava").output).contains("warning: [NullAway]")
        }
    }

    @Nested
    inner class Configuration {

        @Test
        fun `NullAway without a scope fails with the properties to set`() {
            project("errorprone.enabled" to "true")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().buildAndFail("compileJava").output)
                .contains("errorprone.nullaway.annotatedPackages")
                .contains("errorprone.nullaway.onlyNullMarked")
        }

        @Test
        fun `an unknown severity names the property`() {
            project(*on, "errorprone.nullaway.severity" to "fatal")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().buildAndFail("compileJava").output)
                .contains("errorprone.nullaway.severity must be off, warn or error")
        }

        @Test
        fun `a compiler older than JDK 21 is refused before any toolchain is looked up`() {
            project(*on, "jdkVersion" to "17")
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().buildAndFail("compileJava").output).contains("Error Prone needs a compiler on JDK 21")
        }

        @Test
        fun `applying the feature plugin directly is the opt-in`() {
            fixture()
                .withSettings("rootProject.name = \"ep-fixture\"")
                .withBuildScript(
                    """
                    plugins { id("${PluginIds.Feature.ERROR_PRONE}") }
                    repositories { mavenCentral() }
                    errorProneConfig { nullAwayAnnotatedPackages.set(listOf("example")) }
                    """.trimIndent()
                )
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            assertThat(fixture().buildAndFail("compileJava").output).contains("error: [NullAway]")
        }
    }

    @Nested
    inner class WerrorPolicy {

        @Test
        fun `at error the javac lint warnings stay fatal`() {
            project(*on)
                .withSourceFile("src/main/java/example/Raw.java", rawType)

            val result = fixture().buildAndFail("compileJava")

            assertThat(result.output).contains("[rawtypes]").contains("warnings found and -Werror specified")
        }

        @Test
        fun `a NullAway warning does not fail the build because -Werror is dropped`() {
            project(*on, "errorprone.nullaway.severity" to "warn")
                .withSourceFile("src/main/java/example/Nullish.java", violating)
                .withSourceFile("src/main/java/example/Raw.java", rawType)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(result.output).contains("[NullAway]").contains("[rawtypes]")
        }

        @Test
        fun `a project that did not opt in keeps -Werror`() {
            project().withSourceFile("src/main/java/example/Raw.java", rawType)

            assertThat(fixture().buildAndFail("compileJava").output).contains("-Werror specified")
        }
    }

    @Nested
    inner class BuiltInChecks {

        private val unusedField = """
            package example;

            public final class Unused {
                private final int count = 1;
            }
        """.trimIndent()

        @Test
        fun `the built-in warnings are off by default so a new release breaks nobody`() {
            project(*on).withSourceFile("src/main/java/example/Unused.java", unusedField)

            assertThat(fixture().build("compileJava").output).doesNotContain("UnusedVariable")
        }

        @Test
        fun `at warn they are reported and the build succeeds`() {
            project(*on, "errorprone.builtinWarnings" to "warn")
                .withSourceFile("src/main/java/example/Unused.java", unusedField)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(result.output).contains("[UnusedVariable]")
        }

        @Test
        fun `at error they fail the build through -Werror`() {
            project(*on, "errorprone.builtinWarnings" to "error")
                .withSourceFile("src/main/java/example/Unused.java", unusedField)

            assertThat(fixture().buildAndFail("compileJava").output).contains("[UnusedVariable]")
        }

        @Test
        fun `the checks that are errors by default always run`() {
            project(*on)
                .withSourceFile(
                    "src/main/java/example/Wrong.java",
                    """
                    package example;

                    public final class Wrong {
                        public static void fail() {
                            new IllegalStateException("never thrown");
                        }
                    }
                    """.trimIndent()
                )

            assertThat(fixture().buildAndFail("compileJava").output).contains("[DeadException]")
        }
    }

    @Nested
    inner class SourceSets {

        private val testSources = """
            package example;

            public final class WrongTest {
                public static void fail() {
                    new IllegalStateException("never thrown");
                }

                public static String value() {
                    return null;
                }
            }
        """.trimIndent()

        @Test
        fun `test sources are not analysed by default`() {
            project(*on).withSourceFile("src/test/java/example/WrongTest.java", testSources)

            assertThat(fixture().build("compileTestJava").taskSucceeded(":compileTestJava")).isTrue()
        }

        @Test
        fun `with testCode the built-in checks run on test sources but NullAway does not`() {
            project(*on, "errorprone.testCode" to "true")
                .withSourceFile("src/test/java/example/WrongTest.java", testSources)

            val output = fixture().buildAndFail("compileTestJava").output

            assertThat(output).contains("[DeadException]").doesNotContain("NullAway")
        }
    }

    @Nested
    inner class GeneratedSources {

        private fun withProcessor(vararg properties: Pair<String, String>): GradleProjectFixture =
            project(*properties, buildScript = """
                dependencies {
                    compileOnly(project(":proc"))
                    annotationProcessor(project(":proc"))
                }
            """.trimIndent())
                .withSubproject("proc", "plugins { java }")
                .withSettings("rootProject.name = \"ep-fixture\"\ninclude(\"proc\")")
                .withSourceFile(
                    "proc/src/main/java/proc/Gen.java",
                    "package proc;\n\npublic @interface Gen {\n}\n",
                )
                .withSourceFile(
                    "proc/src/main/java/proc/GenProcessor.java",
                    """
                    package proc;

                    import java.io.IOException;
                    import java.io.Writer;
                    import java.util.Set;
                    import javax.annotation.processing.AbstractProcessor;
                    import javax.annotation.processing.RoundEnvironment;
                    import javax.lang.model.SourceVersion;
                    import javax.lang.model.element.TypeElement;

                    public final class GenProcessor extends AbstractProcessor {
                        private boolean done;

                        @Override
                        public Set<String> getSupportedAnnotationTypes() {
                            return Set.of("proc.Gen");
                        }

                        @Override
                        public SourceVersion getSupportedSourceVersion() {
                            return SourceVersion.latestSupported();
                        }

                        @Override
                        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                            if (done || annotations.isEmpty()) {
                                return false;
                            }
                            done = true;
                            try (Writer out = processingEnv.getFiler().createSourceFile("example.FromProcessor").openWriter()) {
                                out.write("package example;\n\npublic final class FromProcessor {\n"
                                    + "    public static String value() {\n        return null;\n    }\n}\n");
                            } catch (IOException e) {
                                throw new IllegalStateException(e);
                            }
                            return true;
                        }
                    }
                    """.trimIndent()
                )
                .withSourceFile(
                    "proc/src/main/resources/META-INF/services/javax.annotation.processing.Processor",
                    "proc.GenProcessor\n",
                )
                .withSourceFile(
                    "src/main/java/example/Marker.java",
                    "package example;\n\n@proc.Gen\npublic final class Marker {\n}\n",
                )

        @Test
        fun `annotation processor output with a violation is not flagged`() {
            withProcessor(*on)

            val result = fixture().build("compileJava")

            assertThat(result.taskSucceeded(":compileJava")).isTrue()
            assertThat(File(tempDir, "build/generated/sources/annotationProcessor/java/main/example/FromProcessor.java"))
                .exists()
            assertThat(result.output).doesNotContain("NullAway")
        }

        @Test
        fun `the exclusion is the path, so a pattern that matches nothing makes the same file fail`() {
            withProcessor(*on, "errorprone.excludedPaths" to "does-not-match-anything")

            val output = fixture().buildAndFail("compileJava").output

            assertThat(output).contains("FromProcessor.java").contains("[NullAway]")
        }

        @Test
        fun `the project's own source next to the generated one is still checked`() {
            withProcessor(*on)
                .withSourceFile("src/main/java/example/Nullish.java", violating)

            val output = fixture().buildAndFail("compileJava").output

            assertThat(output).contains("Nullish.java").doesNotContain("FromProcessor.java:")
        }
    }
}
