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
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The compile and Error Prone plugins in a multi-project build under Isolated Projects and the configuration
 * cache: a project only reads its own model, the cache entry is stored and the second run reuses it.
 */
class IsolatedProjectsErrorProneTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun build(properties: Array<Pair<String, String>>): GradleProjectFixture {
        val script = """
            plugins { id("${PluginIds.Feature.COMPILE_JAVA}") }
            repositories { mavenCentral() }
        """.trimIndent()
        return fixture()
            .withSettings("rootProject.name = \"ep-ip\"\ninclude(\"a\", \"b\")")
            .withProperties(*properties)
            .withSubproject("a", script)
            .withSubproject("b", script)
            .withSourceFile(
                "a/src/main/java/example/A.java",
                "package example;\n\npublic final class A {\n    public static String value() {\n        return null;\n    }\n}\n",
            )
            .withSourceFile("b/src/main/java/example/B.java", "package example;\n\npublic final class B {\n}\n")
    }

    @Test
    fun `the compile and Error Prone plugins are declared compatible, the others of the module are not`() {
        fun declaration(suffix: String): String? {
            val resource = "/META-INF/gradle-plugins/dev.daymor.ultimanexus.jvm.gradle.$suffix.properties"
            val stream = requireNotNull(javaClass.getResourceAsStream(resource)) { "No plugin descriptor $resource" }
            return java.util.Properties().apply { stream.use { load(it) } }
                .getProperty("compatibility.feature.isolated-projects")
        }

        assertThat(declaration("feature.compile-java")).isEqualTo("DECLARED_SUPPORTED")
        assertThat(declaration("feature.error-prone")).isEqualTo("DECLARED_SUPPORTED")
        assertThat(declaration("feature.javadoc")).isEqualTo("DECLARED_UNSUPPORTED")
    }

    @Test
    fun `the compile plugin without Error Prone is clean under isolated projects`() {
        build(emptyArray())

        val result = fixture().buildIsolated("compileJava")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.taskSucceeded(":a:compileJava")).isTrue()
    }

    @Test
    fun `Error Prone with NullAway is clean under isolated projects and reuses the configuration cache`() {
        build(
            arrayOf(
                "errorprone.enabled" to "true",
                "errorprone.nullaway.annotatedPackages" to "example",
                "errorprone.nullaway.severity" to "warn",
            )
        )

        val first = fixture().buildIsolated("compileJava")
        val second = fixture().buildIsolated("compileJava", "--rerun-tasks")

        assertThat(fixture().isolatedProjectsViolations(first.output)).isEmpty()
        assertThat(first.output).contains("warning: [NullAway]")
        assertThat(first.taskSucceeded(":a:compileJava")).isTrue()
        assertThat(second.output).contains("Reusing configuration cache")
        assertThat(second.output).contains("warning: [NullAway]")
    }

    @Test
    fun `a failing NullAway compilation is the build failure, not a configuration problem`() {
        build(arrayOf("errorprone.enabled" to "true", "errorprone.nullaway.annotatedPackages" to "example"))

        val result = fixture().isolatedProjectsRunner("compileJava").buildAndFail()

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("error: [NullAway]")
    }
}
