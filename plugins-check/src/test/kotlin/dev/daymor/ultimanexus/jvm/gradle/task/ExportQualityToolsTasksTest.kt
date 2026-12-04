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

package dev.daymor.ultimanexus.jvm.gradle.task

import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ExportQualityToolsTasksTest {

    @TempDir lateinit var tempDir: File

    private val project by lazy { ProjectBuilder.builder().withProjectDir(tempDir).build() }

    private fun projectTask(): ExportProjectQualityToolsTask =
        project.tasks.register("exportProjectQualityTools", ExportProjectQualityToolsTask::class.java).get().also {
            it.projectPath.set(":lib")
            it.projectDirectory.set(File(tempDir, "lib").absolutePath)
            it.buildDirectory.set(File(tempDir, "lib/build").absolutePath)
            it.outputFile.set(File(tempDir, "out/project.json"))
            it.configDirectory.set(File(tempDir, "out/config"))
        }

    @Test
    fun `omits tools that are not enabled`() {
        val task = projectTask()

        task.export()

        val json = task.outputFile.get().asFile.readText()
        assertThat(json).contains("\"path\": \":lib\"").contains("\"tools\": {}").contains("\"sourceSets\": []")
    }

    @Test
    fun `writes tool details and materialises configuration text`() {
        val jar = File(tempDir, "tool.jar").apply { writeText("x") }
        val rules = File(tempDir, "rules.xml").apply { writeText("<ruleset/>") }
        val task = projectTask()
        task.checkstyle.enabled.set(true)
        task.checkstyle.version.set("10.0")
        task.checkstyle.classpath.from(jar)
        task.checkstyle.configText.set("<module name=\"Checker\"/>")
        task.checkstyle.configProperties.put("checkstyle.header.file", "/h.txt")
        task.pmd.enabled.set(true)
        task.pmd.configFiles.from(rules, File(tempDir, "missing.xml"))

        task.export()

        val json = task.outputFile.get().asFile.readText()
        assertThat(json).contains("\"version\": \"10.0\"").contains(jar.absolutePath)
        assertThat(json).contains("\"checkstyle.header.file\": \"/h.txt\"")
        assertThat(json).contains(rules.absolutePath)
        assertThat(json).contains("\"absent\": [").contains("missing.xml").contains("The file does not exist")
        assertThat(File(tempDir, "out/config/checkstyle.xml").readText()).isEqualTo("<module name=\"Checker\"/>")
    }

    @Test
    fun `notes that annotation processor suppressions are not merged when the project is not compiled`() {
        val task = projectTask()
        task.pmd.enabled.set(true)
        val missing = File(tempDir, "lib/build/classes/java/main")
        task.sourceSets.create("main").classesDirs.add(missing.absolutePath)
        task.mainClassesDirs.from(missing)

        task.export()

        assertThat(task.outputFile.get().asFile.readText()).contains("the project has not been compiled")
    }

    @Test
    fun `adds no compile note when the classes exist`() {
        val classes = File(tempDir, "lib/build/classes/java/main").apply { mkdirs() }
        val task = projectTask()
        task.pmd.enabled.set(true)
        task.sourceSets.create("main").classesDirs.add(classes.absolutePath)
        task.mainClassesDirs.from(classes)

        task.export()

        assertThat(task.outputFile.get().asFile.readText()).doesNotContain("has not been compiled")
    }

    @Test
    fun `writes the javac options of a source set`() {
        val task = projectTask()
        val main = task.sourceSets.create("main")
        main.javaSourceDirs.set(listOf("/p/src/main/java"))
        main.resourceDirs.set(emptyList())
        main.classesDirs.set(listOf("/p/build/classes/java/main"))
        main.compilerArgs.set(listOf("-Xlint:all", "-Werror", "-parameters"))
        main.encoding.set("UTF-8")
        main.release.set("17")

        task.export()

        val json = task.outputFile.get().asFile.readText()
        assertThat(json).contains("\"name\": \"main\"").contains("\"-Xlint:all\"").contains("\"-Werror\"")
        assertThat(json).contains("\"encoding\": \"UTF-8\"").contains("\"parameters\": true").contains("\"release\": \"17\"")
    }

    @Test
    fun `aggregate task embeds fragments sorted by path`() {
        val b = File(tempDir, "b/project.json").apply { parentFile.mkdirs(); writeText("{\n  \"path\": \":b\"\n}\n") }
        val a = File(tempDir, "a/project.json").apply { parentFile.mkdirs(); writeText("{\n  \"path\": \":a\"\n}\n") }
        val task = project.tasks.register("exportQualityTools", ExportQualityToolsTask::class.java).get()
        task.fragments.from(b, a)
        task.rootDirectory.set(tempDir.absolutePath)
        task.outputFile.set(File(tempDir, "tools.json"))

        task.export()

        val json = File(tempDir, "tools.json").readText()
        assertThat(json).contains("\"schemaVersion\": 1")
        assertThat(json.indexOf(":a")).isGreaterThan(0).isLessThan(json.indexOf(":b"))
    }
}
