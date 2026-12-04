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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The Spring Boot Gradle plugin's `BootJar` task reads `Project.group` of every project when it is created, which
 * Isolated Projects rejects (upstream spring-projects/spring-boot#43755, blocked on gradle/gradle#31973; still
 * failing on Spring Boot 4.1.1 with Gradle 9.8.1, checked 2026-10-22). Our plugin adds nothing to it, so a build
 * that packages an application runs that invocation without Isolated Projects. The second test pins the upstream
 * defect: when it fails, the limitation is gone and `isolated-projects.adoc` must be updated.
 */
class IsolatedProjectsSpringBootTest {

    @TempDir
    lateinit var tempDir: File

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun project() {
        fixture()
            .withSettings("rootProject.name = \"boot-fixture\"\ninclude(\"app\")")
            .withBuildScript("")
            .withSubproject("app", "plugins { id(\"${PluginIds.Feature.SPRING_BOOT_APPLICATION}\") }")
            .withSourceFile("app/src/main/java/example/App.java", "package example;\n\npublic final class App {\n}\n")
    }

    @Test
    fun `the application plugin configures under isolated projects until a boot jar is requested`() {
        project()

        val result = fixture().buildIsolated(":app:help")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
    }

    @Test
    fun `creating the boot jar still violates isolated projects upstream`() {
        project()

        val result = fixture().isolatedProjectsRunner(":app:bootJar", "--dry-run").buildAndFail()

        assertThat(result.output).contains("cannot access 'Project.group'")
    }
}
