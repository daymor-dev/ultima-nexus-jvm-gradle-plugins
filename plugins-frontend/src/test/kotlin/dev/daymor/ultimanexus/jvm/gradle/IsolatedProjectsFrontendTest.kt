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
 * The frontend plugins (and the Vaadin and node Gradle plugins they apply) configure a Java project and list all
 * of its tasks under Isolated Projects. Recorded status: docs/modules/ROOT/pages/isolated-projects.adoc.
 */
class IsolatedProjectsFrontendTest {

    @TempDir
    lateinit var tempDir: File

    @ParameterizedTest
    @ValueSource(
        strings = [
            "dev.daymor.ultimanexus.jvm.gradle.feature.htmx-frontend",
            "dev.daymor.ultimanexus.jvm.gradle.feature.vaadin-frontend",
            "dev.daymor.ultimanexus.jvm.gradle.feature.translation-check"
        ]
    )
    fun `the plugin configures and lists its tasks under isolated projects`(pluginId: String) {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-frontend\"")
            .withBuildScript("plugins {\n    `java-library`\n    id(\"$pluginId\")\n}")

        val result = fixture.buildIsolated("tasks", "--all")

        assertThat(fixture.isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }

    /**
     * The Vaadin Gradle plugin reacts to the Spring Boot plugin by creating `bootJar` eagerly, while the project is
     * configured. Creating `BootJar` reads `Project.group` of every project, which Isolated Projects rejects
     * (spring-boot#43755, blocked on gradle/gradle#31973, see IsolatedProjectsSpringBootTest), so a project that
     * applies both fails at configuration, whatever task is requested, even `help`. A Spring Boot project without
     * Vaadin configures: its `bootJar` is only created lazily. Both tests pin that upstream behaviour: when the
     * second fails, the limitation is gone and `isolated-projects.adoc` must be updated.
     */
    @Test
    fun `a spring boot project without vaadin configures under isolated projects until a boot jar is requested`() {
        val fixture = springBootFixture(withVaadin = false)

        val result = fixture.buildIsolated(":app:help")

        assertThat(fixture.isolatedProjectsViolations(result.output)).isEmpty()
    }

    @Test
    fun `vaadin with spring boot still creates the boot jar eagerly and violates isolated projects upstream`() {
        val fixture = springBootFixture(withVaadin = true)

        val result = fixture.isolatedProjectsRunner(":app:help").buildAndFail()

        assertThat(result.output).contains("cannot access 'Project.group'")
    }

    private fun springBootFixture(withVaadin: Boolean): GradleProjectFixture {
        val vaadinPlugin = if (withVaadin) "\n    id(\"dev.daymor.ultimanexus.jvm.gradle.feature.vaadin-frontend\")" else ""
        return GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-vaadin-boot\"\ninclude(\"app\")")
            .withBuildScript("plugins { id(\"org.springframework.boot\") version \"4.1.1\" apply false }")
            .withSubproject(
                "app",
                """
                plugins {
                    `java-library`
                    id("org.springframework.boot")$vaadinPlugin
                }
                """.trimIndent()
            )
    }
}
