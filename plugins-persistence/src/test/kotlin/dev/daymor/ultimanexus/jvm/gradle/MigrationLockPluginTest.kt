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
import dev.daymor.ultimanexus.jvm.gradle.test.outputContains
import dev.daymor.ultimanexus.jvm.gradle.test.taskFailed
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MigrationLockPluginTest {

    @TempDir
    lateinit var tempDir: File

    private fun consumer(): GradleProjectFixture =
        GradleProjectFixture(tempDir)
            .withSettings(
                """
                rootProject.name = "consumer"
                include("processor")
                """.trimIndent()
            )
            .withSubproject("processor", "plugins {\n    java\n}")
            .withSourceFile("processor/src/main/java/demo/LockEcho.java", PROCESSOR_SOURCE)
            .withSourceFile(
                "processor/src/main/resources/META-INF/services/javax.annotation.processing.Processor",
                "demo.LockEcho"
            )
            .withSourceFile("src/main/java/demo/App.java", "package demo;\n\npublic class App {\n}\n")
            .withBuildScript(
                """
                plugins {
                    id("${PluginIds.Feature.MIGRATION_LOCK}")
                }

                dependencies {
                    annotationProcessor(project(":processor"))
                }
                """.trimIndent()
            )

    @Test
    fun `a first build without a committed lock compiles and verification names the task that records it`() {
        val result = consumer().buildAndFail("verifyMigrationLock")

        assertThat(result.taskSucceeded(":compileJava")).isTrue()
        assertThat(result.taskFailed(":verifyMigrationLock")).isTrue()
        assertThat(result.outputContains("Run './gradlew :updateMigrationLock' and commit the result.")).isTrue()
    }

    @Test
    fun `updating records the generated lock and verification then passes`() {
        val fixture = consumer()

        fixture.build("updateMigrationLock")
        val result = fixture.build("verifyMigrationLock")

        assertThat(File(tempDir, "migrations.lock").readText()).isEqualTo("001 create_widget\n")
        assertThat(result.taskSucceeded(":verifyMigrationLock")).isTrue()
    }

    @Test
    fun `the generator reads the committed lock through the processor option`() {
        val fixture = consumer().withSourceFile("migrations.lock", "001 create_widget\n002 create_gadget\n")

        fixture.build("updateMigrationLock")

        assertThat(File(tempDir, "migrations.lock").readText())
            .isEqualTo("001 create_widget\n002 create_gadget\n")
    }

    @Test
    fun `a project whose generator writes no lock passes verification`() {
        val result = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"plain\"")
            .withSourceFile("src/main/java/demo/App.java", "package demo;\n\npublic class App {\n}\n")
            .withBuildScript("plugins {\n    id(\"${PluginIds.Feature.MIGRATION_LOCK}\")\n}")
            .build("check")

        assertThat(result.taskSucceeded(":verifyMigrationLock")).isTrue()
    }

    private companion object {
        val PROCESSOR_SOURCE =
            """
            package demo;

            import java.io.IOException;
            import java.io.UncheckedIOException;
            import java.io.Writer;
            import java.nio.charset.StandardCharsets;
            import java.nio.file.Files;
            import java.nio.file.Path;
            import java.util.Set;
            import javax.annotation.processing.AbstractProcessor;
            import javax.annotation.processing.RoundEnvironment;
            import javax.lang.model.SourceVersion;
            import javax.lang.model.element.TypeElement;
            import javax.tools.StandardLocation;

            public class LockEcho extends AbstractProcessor {

                private boolean written;

                @Override
                public Set<String> getSupportedAnnotationTypes() {
                    return Set.of("*");
                }

                @Override
                public Set<String> getSupportedOptions() {
                    return Set.of("ultimanexus.migration.lock");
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
                    try {
                        Path committed = Path.of(processingEnv.getOptions().get("ultimanexus.migration.lock"));
                        String lock = Files.isRegularFile(committed)
                            ? Files.readString(committed, StandardCharsets.UTF_8)
                            : "001 create_widget\n";
                        try (Writer out = processingEnv.getFiler()
                            .createResource(StandardLocation.CLASS_OUTPUT, "", "META-INF/db/migration.lock")
                            .openWriter()) {
                            out.write(lock);
                        }
                    } catch (IOException failure) {
                        throw new UncheckedIOException(failure);
                    }
                    return false;
                }
            }
            """.trimIndent()
    }
}
