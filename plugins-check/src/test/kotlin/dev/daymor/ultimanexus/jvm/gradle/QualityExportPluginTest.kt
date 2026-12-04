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
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import dev.daymor.ultimanexus.jvm.gradle.test.taskUpToDate
import groovy.json.JsonSlurper
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * GradleTestKit tests of the `exportQualityTools` task on a small multi-project build whose only Java project
 * applies Checkstyle, PMD and SpotBugs. Resolving the tool classpaths needs Maven Central or a warm Gradle cache.
 */
class QualityExportPluginTest {

    @TempDir
    lateinit var tempDir: File

    private val exportPluginId = "dev.daymor.ultimanexus.jvm.gradle.check.quality-export"

    private fun fixture() = GradleProjectFixture(tempDir)

    @BeforeEach
    fun createProject() {
        fixture()
            .withSettings(
                """
                rootProject.name = "fixture"
                include("lib")
                """.trimIndent()
            )
            .withBuildScript("plugins { id(\"$exportPluginId\") }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    checkstyle
                    pmd
                    id("com.github.spotbugs")
                    id("$exportPluginId")
                }

                repositories {
                    mavenCentral()
                }

                tasks.withType<JavaCompile>().configureEach {
                    options.encoding = "UTF-8"
                    options.release = 17
                    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror", "-parameters"))
                }

                pmd {
                    ruleSets = listOf()
                    ruleSetFiles = files(rootProject.file("config/pmd/ruleset.xml"))
                }
                """.trimIndent()
            )
            .withSourceFile("lib/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")
            .withSourceFile(
                "config/checkstyle/checkstyle.xml",
                """
                <?xml version="1.0"?>
                <!DOCTYPE module PUBLIC "-//Checkstyle//DTD Checkstyle Configuration 1.3//EN"
                    "https://checkstyle.org/dtds/configuration_1_3.dtd">
                <module name="Checker">
                  <module name="TreeWalker">
                    <module name="UnusedImports"/>
                  </module>
                </module>
                """.trimIndent()
            )
            .withSourceFile(
                "config/pmd/ruleset.xml",
                """
                <?xml version="1.0"?>
                <ruleset name="fixture" xmlns="http://pmd.sourceforge.net/ruleset/2.0.0">
                  <description>Fixture ruleset</description>
                  <rule ref="category/java/bestpractices.xml/UnusedPrivateField"/>
                </ruleset>
                """.trimIndent()
            )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parse(file: File): Map<String, Any?> = JsonSlurper().parse(file) as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.obj(key: String): Map<String, Any?> = this[key] as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.list(key: String): List<Any?> = this[key] as List<Any?>

    private val output get() = File(tempDir, "build/quality-tools/tools.json")

    @Test
    fun `writes a schema-versioned file covering the Java project`() {
        val result = fixture().build("exportQualityTools")

        assertThat(result.taskSucceeded(":exportQualityTools")).isTrue()
        val json = parse(output)
        assertThat(json["schemaVersion"]).isEqualTo(1)
        assertThat(json.list("projects").map { (it as Map<*, *>)["path"] }).containsExactly(":lib")
    }

    @Test
    fun `records tool versions classpaths and configuration files that exist`() {
        fixture().build("exportQualityTools")

        val lib = parse(output).list("projects").single() as Map<*, *>
        @Suppress("UNCHECKED_CAST") val tools = lib["tools"] as Map<String, Map<String, Any?>>
        assertThat(tools.keys).containsExactlyInAnyOrder("checkstyle", "pmd", "spotbugs")
        tools.forEach { (name, tool) ->
            assertThat(tool["version"]).describedAs("$name version").isNotNull()
            val classpath = tool.list("classpath").map { File(it as String) }
            assertThat(classpath).describedAs("$name classpath").isNotEmpty().allMatch { it.exists() }
        }
        val checkstyleConfig = File(tools.getValue("checkstyle")["configText"] as String)
        assertThat(checkstyleConfig).exists().content().contains("UnusedImports")
        assertThat(tools.getValue("checkstyle").obj("settings")).containsKey("configDirectory")
        val pmdConfigs = tools.getValue("pmd").list("configFiles").map { File(it as String) }
        assertThat(pmdConfigs).hasSize(1).allMatch { it.exists() && it.name == "ruleset.xml" }
    }

    @Test
    fun `records source sets with directories classpaths and javac options`() {
        fixture().build("exportQualityTools")

        val lib = parse(output).list("projects").single() as Map<*, *>
        @Suppress("UNCHECKED_CAST") val sourceSets = (lib["sourceSets"] as List<Map<String, Any?>>).associateBy { it["name"] }
        assertThat(sourceSets.keys).contains("main", "test")
        val main = sourceSets.getValue("main")
        assertThat(main.list("javaSourceDirs").map { File(it as String) }).anyMatch { it.endsWith("src/main/java") }
        assertThat(main.list("classesDirs")).isNotEmpty()
        assertThat(main["generatedSourcesDir"] as String).endsWith("generated/sources/annotationProcessor/java/main")
        assertThat(main).containsKeys("compileClasspath", "runtimeClasspath", "annotationProcessorPath", "toolchainLanguageVersion")
        assertThat(sourceSets.getValue("test").list("runtimeClasspath").map { File(it as String) })
            .anyMatch { it.path.replace(File.separatorChar, '/').endsWith("build/classes/java/main") }
        assertThat(main["release"]).isEqualTo("17")
        val javac = main.obj("javac")
        assertThat(javac.list("compilerArgs")).contains("-Xlint:all", "-Werror", "-parameters")
        assertThat(javac["encoding"]).isEqualTo("UTF-8")
        assertThat(javac["parameters"]).isEqualTo(true)
        assertThat(main.obj("pmd").list("ruleSetFiles")).hasSize(1)
    }

    @Test
    fun `honours the output file property`() {
        fixture().build("exportQualityTools", "-PqualityExport.outputFile=out/custom.json")

        assertThat(File(tempDir, "out/custom.json")).exists()
        assertThat(output).doesNotExist()
    }

    @Test
    fun `is up to date when nothing changed`() {
        fixture().build("exportQualityTools")

        val second = fixture().build("exportQualityTools")

        assertThat(second.taskUpToDate(":exportQualityTools")).isTrue()
        assertThat(second.taskUpToDate(":lib:exportProjectQualityTools")).isTrue()
    }

    @Test
    fun `reruns when a javac option changes`() {
        fixture().build("exportQualityTools")
        val script = File(tempDir, "lib/build.gradle.kts")
        script.writeText(script.readText().replace("\"-parameters\"", "\"-parameters\", \"-Xdoclint:none\""))

        val second = fixture().build("exportQualityTools")

        assertThat(second.taskSucceeded(":lib:exportProjectQualityTools")).isTrue()
        assertThat(output.readText()).contains("-Xdoclint:none")
    }

    @Test
    fun `is compatible with the configuration cache`() {
        fixture().build("exportQualityTools", "--configuration-cache")

        val second = fixture().build("exportQualityTools", "--configuration-cache")

        assertThat(second.output).contains("Reusing configuration cache")
        assertThat(second.taskUpToDate(":exportQualityTools")).isTrue()
        assertThat(output).exists()
    }
}
