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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The aggregation plugin runs under Isolated Projects: the root project never reads another project's model.
 * Which included projects join is decided by variant-aware dependency resolution: a project that offers a JVM
 * runtime variant joins, however it applies its plugins and whether or not it has sources; one that does not
 * (a docs module) stays out.
 */
class IsolatedProjectsAggregationTest {

    @TempDir
    lateinit var tempDir: File

    private val aggregationPlugin = "dev.daymor.ultimanexus.jvm.gradle.feature.aggregation"

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun project(): GradleProjectFixture =
        fixture()
            .withSettings(
                "rootProject.name = \"iso-aggregation\"\n" +
                    "include(\"lib\", \"docs\", \"no-sources\", \"extra-lib\", \"plain-java\")"
            )
            .withBuildScript(
                """
                plugins { id("$aggregationPlugin") }
                val probe = configurations.create("probe") {
                    isCanBeConsumed = false
                    isCanBeResolved = true
                    extendsFrom(configurations["internal"])
                    attributes {
                        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
                        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
                    }
                }
                val joined = probe.incoming.resolutionResult.rootComponent.map { root ->
                    root.dependencies.filterIsInstance<ResolvedDependencyResult>()
                        .map { it.selected.moduleVersion!!.name }.sorted()
                }
                tasks.register("showJoined") {
                    val names = joined
                    doLast { println("joined=" + names.get()) }
                }
                """.trimIndent()
            )
            .withSubproject("lib", "plugins { `java-library` }")
            .withSubproject("docs", "")
            .withSubproject("no-sources", "plugins { `java-library` }")
            .withSubproject("extra-lib", "plugins { `java-library` }")
            .withSubproject("plain-java", "plugins { java }")
            .withSourceFile("lib/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")

    @Test
    fun `projects with a JVM variant join and a docs module stays out under isolated projects`() {
        project()

        val result = fixture().buildIsolated("showJoined")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("joined=[extra-lib, lib, no-sources, plain-java]")
    }

    @Test
    fun `the membership is reused from the configuration cache`() {
        project()
        fixture().buildIsolated("showJoined")

        val second = fixture().buildIsolated("showJoined")

        assertThat(second.output).contains("Configuration cache entry reused")
        assertThat(second.output).contains("joined=[extra-lib, lib, no-sources, plain-java]")
    }

    @Test
    fun `a project that starts applying the Java plugin joins without any source file`() {
        project()
        fixture().buildIsolated("showJoined")
        fixture().withSubproject("docs", "plugins { `java-library` }")

        val second = fixture().buildIsolated("showJoined")

        assertThat(second.output).contains("joined=[docs, extra-lib, lib, no-sources, plain-java]")
    }

    @Test
    fun `the root bundle and the application bundle configure under isolated projects`() {
        fixture()
            .withSettings("rootProject.name = \"iso-root\"\ninclude(\"lib\")")
            .withBuildScript("plugins { id(\"dev.daymor.ultimanexus.jvm.gradle.bundle.gradle-project-root\") }")
            .withSubproject("lib", "plugins { id(\"dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-jvm-application\") }")
            .withSourceFile("lib/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")
        File(tempDir, ".git/hooks").mkdirs()

        val result = fixture().buildIsolated(":help", ":lib:help")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }
}
