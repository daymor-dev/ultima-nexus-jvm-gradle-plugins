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
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * GradleTestKit tests of the defaults of the Checkstyle, PMD, SpotBugs and dependency-analysis plugins: source-set
 * selection, the merged quality report, and the guard against silent fallbacks to generic defaults. Resolving the
 * tool classpaths needs Maven Central or a warm Gradle cache.
 */
class QualityDefaultsPluginTest {

    @TempDir
    lateinit var tempDir: File

    private val checkstylePlugin = "dev.daymor.ultimanexus.jvm.gradle.check.checkstyle"
    private val spotbugsPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.spotbugs"
    private val dependenciesRootPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.dependencies.root"

    private fun fixture() = GradleProjectFixture(tempDir)

    private val checkstyleConfig = """
        <?xml version="1.0"?>
        <!DOCTYPE module PUBLIC "-//Checkstyle//DTD Checkstyle Configuration 1.3//EN"
            "https://checkstyle.org/dtds/configuration_1_3.dtd">
        <module name="Checker">
          <module name="TreeWalker">
            <module name="UnusedImports"/>
          </module>
        </module>
    """.trimIndent()

    private fun checkstyleProject(properties: Array<Pair<String, String>>, checkArtifactResolvable: Boolean = true): GradleProjectFixture {
        val repositories = if (checkArtifactResolvable) {
            "repositories { mavenCentral() }"
        } else {
            "repositories { mavenCentral { content { excludeGroup(\"dev.daymor.ultima-nexus.jvm\") } } }"
        }
        return fixture()
            .withSettings("rootProject.name = \"fixture\"")
            .withProperties(*properties)
            .withBuildScript(
                """
                plugins {
                    java
                    id("$checkstylePlugin")
                }
                $repositories
                """.trimIndent()
            )
            .withSourceFile("src/main/java/example/Hello.java", "package example;\n\nimport java.util.List;\n\npublic final class Hello {\n}\n")
            .withSourceFile("config/checkstyle/checkstyle.xml", checkstyleConfig)
    }

    private val customConfig = arrayOf("checkstyle.configFile" to "config/checkstyle/checkstyle.xml")

    @Test
    fun `SpotBugs is enabled on main only by default`() {
        val result = spotbugsProject(emptyArray()).build("showSpotbugsTasks")

        assertThat(result.output).contains("spotbugsMain=true", "spotbugsTest=false", "spotbugsIntegrationTest=false")
    }

    @Test
    fun `SpotBugs runs on a source set opted in by property`() {
        val result = spotbugsProject(arrayOf("spotbugs.additionalSourceSets" to "integrationTest"))
            .build("showSpotbugsTasks")

        assertThat(result.output).contains("spotbugsMain=true", "spotbugsTest=false", "spotbugsIntegrationTest=true")
    }

    private fun spotbugsProject(properties: Array<Pair<String, String>>): GradleProjectFixture =
        fixture()
            .withSettings("rootProject.name = \"fixture\"")
            .withProperties(*(properties + ("check.allowGenericDefaults" to "true")))
            .withBuildScript(
                """
                import com.github.spotbugs.snom.SpotBugsTask

                plugins {
                    java
                    id("$spotbugsPlugin")
                }
                repositories { mavenCentral() }

                sourceSets.create("integrationTest")

                tasks.register("showSpotbugsTasks") {
                    val flags = provider { tasks.withType<SpotBugsTask>().joinToString("\n") { "${'$'}{it.name}=${'$'}{it.enabled}" } }
                    doLast { println(flags.get()) }
                }
                """.trimIndent()
            )

    @Test
    fun `a quality lifecycle task runs the tool without failing it and the report fails the build`() {
        val result = checkstyleProject(customConfig).runner("qualityFast", "--continue").buildAndFail()

        assertThat(result.output).contains("Quality tools reported 1 finding(s)")
        val summary = File(tempDir, "build/reports/quality/summary.txt")
        assertThat(summary).exists().content().contains("Checkstyle: 1 finding(s)", "UnusedImports")
        assertThat(File(tempDir, "build/reports/quality/quality.sarif")).exists().content().contains("\"version\": \"2.1.0\"")
        assertThat(result.output).doesNotContain("Task :checkstyleMain FAILED")
    }

    @Test
    fun `a tool task run alone fails natively and writes no merged report`() {
        val result = checkstyleProject(customConfig).runner("checkstyleMain").buildAndFail()

        assertThat(result.output).contains("Task :checkstyleMain FAILED")
        assertThat(File(tempDir, "build/reports/quality/summary.txt")).doesNotExist()
    }

    @Test
    fun `a custom config path to a missing file fails with an actionable message`() {
        val result = checkstyleProject(arrayOf("checkstyle.configFile" to "config/checkstyle/missing.xml"))
            .runner("checkstyleMain").buildAndFail()

        assertThat(result.output).contains("checkstyle.configFile", "missing.xml", "does not exist")
    }

    @Test
    fun `an unresolvable check artifact without own configuration fails instead of using generic defaults`() {
        val result = checkstyleProject(emptyArray(), checkArtifactResolvable = false).runner("checkstyleMain").buildAndFail()

        assertThat(result.output).contains("generic defaults", "check.allowGenericDefaults=true")
    }

    @Test
    fun `allowGenericDefaults silences the guard`() {
        val result = checkstyleProject(arrayOf("check.allowGenericDefaults" to "true"), checkArtifactResolvable = false)
            .runner("checkstyleMain").buildAndFail()

        assertThat(result.output).doesNotContain("generic defaults")
    }

    @Test
    fun `help works offline even when the check artifact cannot be resolved`() {
        val result = checkstyleProject(emptyArray(), checkArtifactResolvable = false).build("help")

        assertThat(result.output).doesNotContain("generic defaults")
    }

    @Test
    fun `dependency analysis skips source sets other than main and test unless included`() {
        val defaults = dependencyAnalysisProject(emptyArray()).build(":lib:tasks", "--all")
        assertThat(defaults.output).contains("computeDominatorTreeCompileMain").doesNotContain("computeDominatorTreeCompileIntegrationTest")

        val included = dependencyAnalysisProject(arrayOf("dependencyAnalysis.includeSourceSets" to "integrationTest"))
            .build(":lib:tasks", "--all")
        assertThat(included.output).contains("computeDominatorTreeCompileIntegrationTest")
    }

    private fun dependencyAnalysisProject(properties: Array<Pair<String, String>>): GradleProjectFixture =
        fixture()
            .withSettings("rootProject.name = \"fixture\"\ninclude(\"lib\")")
            .withProperties(*properties)
            .withBuildScript("plugins { id(\"$dependenciesRootPlugin\") }\nrepositories { mavenCentral() }")
            .withSubproject(
                "lib",
                """
                plugins {
                    `java-library`
                    id("dev.daymor.ultimanexus.jvm.gradle.check.dependencies")
                }
                repositories { mavenCentral() }
                sourceSets.create("integrationTest")
                """.trimIndent()
            )
}
