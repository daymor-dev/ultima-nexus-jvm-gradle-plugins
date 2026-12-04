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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

/**
 * The persistence plugins (and the jOOQ, Flyway and Liquibase Gradle plugins they apply) configure a Java project
 * and list all of its tasks under Isolated Projects. Recorded status: docs/modules/ROOT/pages/isolated-projects.adoc.
 */
class IsolatedProjectsPersistenceTest {

    @TempDir
    lateinit var tempDir: File

    @ParameterizedTest
    @ValueSource(
        strings = [
            "dev.daymor.ultimanexus.jvm.gradle.feature.jooq-codegen",
            "dev.daymor.ultimanexus.jvm.gradle.feature.liquibase",
            "dev.daymor.ultimanexus.jvm.gradle.feature.migration-lock"
        ]
    )
    fun `the plugin configures and lists its tasks under isolated projects`(pluginId: String) {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-persistence\"")
            .withBuildScript("plugins {\n    `java-library`\n    id(\"$pluginId\")\n}")

        val result = fixture.buildIsolated("tasks", "--all")

        assertThat(fixture.isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }

    @Test
    fun `the Flyway plugin is declared unsupported for Isolated Projects and the configuration cache`() {
        val resource = "/META-INF/gradle-plugins/dev.daymor.ultimanexus.jvm.gradle.feature.flyway.properties"
        val stream = requireNotNull(javaClass.getResourceAsStream(resource)) { "No plugin descriptor $resource" }
        val descriptor = java.util.Properties().apply { stream.use { load(it) } }

        assertThat(descriptor.getProperty("compatibility.feature.isolated-projects")).isEqualTo("DECLARED_UNSUPPORTED")
        assertThat(descriptor.getProperty("compatibility.feature.configuration-cache")).isEqualTo("DECLARED_UNSUPPORTED")
    }

    /**
     * Guard for an upstream defect, not a claim of support: the Flyway Gradle plugin (12.8.1, and still the latest
     * 13.11.1 reads the same way) creates its tasks with `Project.getProperties()`, which Isolated Projects rejects;
     * it does not support the configuration cache at all (https://github.com/flyway/flyway/issues/4107, open on
     * 2026-10-22). Our plugin adds nothing to it: applying it and `help` are clean, creating a Flyway task is not.
     * This test fails the day upstream is fixed; that is the signal to move `feature.flyway` into the list above
     * and into `isolatedProjects.compatiblePlugins`.
     */
    @Test
    fun `creating a Flyway task is rejected by the Flyway Gradle plugin itself`() {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-flyway\"")
            .withBuildScript(
                "plugins {\n    `java-library`\n    id(\"dev.daymor.ultimanexus.jvm.gradle.feature.flyway\")\n}"
            )

        val applied = fixture.buildIsolated("help")
        val listing = fixture.isolatedProjectsRunner("tasks", "--all").buildAndFail()

        assertThat(fixture.isolatedProjectsViolations(applied.output)).isEmpty()
        assertThat(listing.output).contains("Could not create task of type 'FlywayCleanTask'")
            .contains("Use of 'Project.getProperties()' is not allowed with Isolated Projects")
    }
}
