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
import org.gradle.api.Project
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class CompileOnlyAnnotationsTest {

    @TempDir
    lateinit var tempDir: File

    private val project: Project by lazy {
        ProjectBuilder.builder().withProjectDir(tempDir).build().also { it.plugins.apply("java-library") }
    }

    private fun coordinatesIn(configuration: String): List<String> =
        project.configurations.getByName(configuration).dependencies.map { "${it.group}:${it.name}:${it.version}" }

    @Test
    fun `adds the library to the named main configuration`() {
        CompileOnlyAnnotations.addTo(project, ANNOTATIONS, "compileOnlyApi")

        assertThat(coordinatesIn("compileOnlyApi")).containsExactly(ANNOTATIONS)
    }

    @Test
    fun `adds the library to the test source set compile-only configuration`() {
        CompileOnlyAnnotations.addTo(project, ANNOTATIONS, "compileOnly")

        assertThat(coordinatesIn("testCompileOnly")).containsExactly(ANNOTATIONS)
    }

    @Test
    fun `adds the library to a source set created afterwards`() {
        CompileOnlyAnnotations.addTo(project, ANNOTATIONS, "compileOnly")

        project.extensions.getByType(SourceSetContainer::class.java).create("functionalTest")

        assertThat(coordinatesIn("functionalTestCompileOnly")).containsExactly(ANNOTATIONS)
    }

    @Test
    fun `keeps the library off every runtime classpath`() {
        CompileOnlyAnnotations.addTo(project, ANNOTATIONS, "compileOnly")

        assertThat(coordinatesIn("implementation") + coordinatesIn("testImplementation")).isEmpty()
    }

    private companion object {

        /** An annotation library coordinate. */
        const val ANNOTATIONS = "com.acme:annotations:1.0"
    }
}
