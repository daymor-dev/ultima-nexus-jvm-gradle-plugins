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
import org.gradle.api.tasks.util.PatternSet
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

class SchemaExtractionHelpersTest {

    private val project: Project = ProjectBuilder.builder().build()

    @Nested
    inner class EnabledWhenSpec {

        @Test
        fun `is satisfied when the flag is true`() {
            val flag = project.objects.property(Boolean::class.java).value(true)

            val satisfied = EnabledWhen(flag).isSatisfiedBy(project.tasks.register("probe").get())

            assertThat(satisfied).isTrue()
        }

        @Test
        fun `is not satisfied when the flag is false`() {
            val flag = project.objects.property(Boolean::class.java).value(false)

            val satisfied = EnabledWhen(flag).isSatisfiedBy(project.tasks.register("probe").get())

            assertThat(satisfied).isFalse()
        }

        @Test
        fun `is not satisfied when the flag is unset`() {
            val flag = project.objects.property(Boolean::class.java)

            val satisfied = EnabledWhen(flag).isSatisfiedBy(project.tasks.register("probe").get())

            assertThat(satisfied).isFalse()
        }

        @Test
        fun `reads the flag when evaluated rather than when constructed`() {
            val flag = project.objects.property(Boolean::class.java).value(false)
            val spec = EnabledWhen(flag)

            flag.set(true)

            assertThat(spec.isSatisfiedBy(project.tasks.register("probe").get())).isTrue()
        }
    }

    @Nested
    inner class RawProcessorOption {

        @Test
        fun `contributes the option with the processor-option prefix`() {
            val option = project.objects.property(String::class.java).value("demo.phase=schema")

            val arguments = RawProcessorOptionArgumentProvider(option).asArguments()

            assertThat(arguments).containsExactly("-Ademo.phase=schema")
        }

        @Test
        fun `contributes nothing when the option is unset`() {
            val option = project.objects.property(String::class.java)

            val arguments = RawProcessorOptionArgumentProvider(option).asArguments()

            assertThat(arguments).isEmpty()
        }

        @Test
        fun `contributes nothing when the option is blank`() {
            val option = project.objects.property(String::class.java).value(" ")

            val arguments = RawProcessorOptionArgumentProvider(option).asArguments()

            assertThat(arguments).isEmpty()
        }

        @Test
        fun `reads the option when the compiler runs rather than when constructed`() {
            val option = project.objects.property(String::class.java)
            val provider = RawProcessorOptionArgumentProvider(option)

            option.set("demo.phase=late")

            assertThat(provider.asArguments()).containsExactly("-Ademo.phase=late")
        }
    }

    @Nested
    inner class LocatedUnderSpec {

        private fun source(path: String): File =
            File(project.projectDir, path).apply {
                parentFile.mkdirs()
                writeText("class X {}")
            }

        private fun namesOutside(directory: String): List<String> =
            project.fileTree(project.projectDir)
                .matching(PatternSet().include("**/*.java").exclude(LocatedUnder(directory)))
                .files
                .map { it.relativeTo(project.projectDir).invariantSeparatorsPath }
                .sorted()

        @Test
        fun `leaves out the files inside the directory and keeps every other one`() {
            source("src/main/java/demo/App.java")
            source("build/generated-sources/jooq/demo/jooq/Tables.java")

            val kept = namesOutside(File(project.projectDir, "build/generated-sources/jooq").path)

            assertThat(kept).containsExactly("src/main/java/demo/App.java")
        }

        @Test
        fun `matches whole path segments, not a common prefix`() {
            source("build/generated-sources/jooq-extra/demo/Extra.java")
            source("build/generated-sources/jooq/demo/jooq/Tables.java")

            val kept = namesOutside(File(project.projectDir, "build/generated-sources/jooq").path)

            assertThat(kept).containsExactly("build/generated-sources/jooq-extra/demo/Extra.java")
        }

        @Test
        fun `normalizes the directory it is given`() {
            source("src/main/java/demo/App.java")
            source("build/generated-sources/jooq/demo/jooq/Tables.java")

            val kept = namesOutside(File(project.projectDir, "build/../build/generated-sources/jooq/").path)

            assertThat(kept).containsExactly("src/main/java/demo/App.java")
        }
    }
}
