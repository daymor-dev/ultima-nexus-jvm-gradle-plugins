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
 * The REAL complete settings bundle, applied alone from a consumer settings file, runs a multi-project build under
 * Isolated Projects: it brings the root, platform and application bundles it applies per project onto the settings
 * class path by itself (it lives in the module that depends on the settings module and the project bundles).
 */
class IsolatedProjectsCompleteBundleTest {

    @TempDir
    lateinit var tempDir: File

    private val completeBundle = "dev.daymor.ultimanexus.jvm.gradle.bundle.ultima-nexus-jvm-complete"

    private fun fixture() = GradleProjectFixture(tempDir)

    private fun consumer(): GradleProjectFixture {
        val fixture = fixture()
            .withSettings("plugins { id(\"$completeBundle\") }\nrootProject.name = \"iso-complete\"")
            .withBuildScript("")
            .withSubproject("bom", "tasks.register(\"kind\") { val platform = project.plugins.hasPlugin(\"java-platform\"); doLast { println(\"bom-platform=\" + platform) } }")
            .withSubproject("app", "tasks.register(\"kind\") { val java = project.plugins.hasPlugin(\"java\"); doLast { println(\"app-java=\" + java) } }")
            .withSourceFile("app/src/main/java/example/Hello.java", "package example;\n\npublic final class Hello {\n}\n")
        File(tempDir, ".git/hooks").mkdirs()
        return fixture
    }

    @Test
    fun `the complete bundle alone configures root, platform and application projects under isolated projects`() {
        consumer()

        val result = fixture().buildIsolated(":bom:kind", ":app:kind")

        assertThat(fixture().isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("bom-platform=true").contains("app-java=true")
    }

    @Test
    fun `the complete bundle configuration is reused from the configuration cache`() {
        consumer()
        fixture().buildIsolated(":app:kind")
        fixture().buildIsolated(":app:kind")

        val third = fixture().buildIsolated(":app:kind")

        assertThat(third.output).contains("Configuration cache entry reused")
    }
}
