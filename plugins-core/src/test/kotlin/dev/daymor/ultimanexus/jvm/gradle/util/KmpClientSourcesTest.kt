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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import org.assertj.core.api.Assertions.assertThat
import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class KmpClientSourcesTest {

    @TempDir
    lateinit var tempDir: File

    private lateinit var server: Project

    private lateinit var client: Project

    private val scaffoldDirectory: File
        get() = File(tempDir, "client/src/commonMain/kotlin")

    private val generatedDirectory: File
        get() = server.layout.buildDirectory.dir(Defaults.UltimaNexusJvm.KMP_GENERATED_SOURCES_PATH).get().asFile

    @BeforeEach
    fun setUp() {
        val root = ProjectBuilder.builder().withProjectDir(tempDir).withName("root").build()
        server = ProjectBuilder.builder().withParent(root).withName("server")
            .withProjectDir(File(tempDir, "server")).build()
        client = ProjectBuilder.builder().withParent(root).withName("client")
            .withProjectDir(File(tempDir, "client")).build()
        server.pluginManager.apply("java")
        KmpClientSources.expose(
            server,
            server.tasks.named("compileJava", JavaCompile::class.java),
            KmpProcessorOptions(OPTION, SCAFFOLD_OPTION),
            scaffoldDirectory,
        )
    }

    @Test
    fun `names the generated directory to the annotation processor`() {
        val compileJava = server.tasks.named("compileJava", JavaCompile::class.java).get()

        assertThat(compileJava.options.allCompilerArgs).contains("-A$OPTION=${generatedDirectory.absolutePath}")
    }

    @Test
    fun `names the multiplatform module's own source set for the files a user owns`() {
        val compileJava = server.tasks.named("compileJava", JavaCompile::class.java).get()

        assertThat(compileJava.options.allCompilerArgs)
            .contains("-A$SCAFFOLD_OPTION=${scaffoldDirectory.absolutePath}")
    }

    @Test
    fun `exposes the generated directory under the multiplatform sources usage`() {
        val elements = server.configurations.getByName(Defaults.UltimaNexusJvm.KMP_SOURCES_ELEMENTS)

        assertThat(elements.isCanBeConsumed).isTrue()
        assertThat(elements.isCanBeResolved).isFalse()
        assertThat(elements.attributes.getAttribute(Usage.USAGE_ATTRIBUTE)?.name)
            .isEqualTo(Defaults.UltimaNexusJvm.KMP_SOURCES_USAGE)
        assertThat(elements.outgoing.artifacts.files.files).containsExactly(generatedDirectory)
    }

    @Test
    fun `resolves the application's generated directory in the multiplatform module`() {
        val sources = KmpClientSources.consume(client, server.path)

        assertThat(sources.get().files).containsExactly(generatedDirectory)
    }

    @Test
    fun `leaves the application's jar out of the multiplatform module`() {
        val sources = KmpClientSources.consume(client, server.path)

        assertThat(sources.get().files).noneMatch { it.name.endsWith(".jar") }
    }

    private companion object {
        const val OPTION = "ultimanexus.kmp.output"
        const val SCAFFOLD_OPTION = "ultimanexus.kmp.scaffold"
    }
}
