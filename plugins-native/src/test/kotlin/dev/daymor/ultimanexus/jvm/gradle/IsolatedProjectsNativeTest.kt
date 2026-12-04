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
 * The GraalVM native plugin (and the GraalVM build tools plugin it applies) configures an application project and
 * lists all of its tasks under Isolated Projects. Recorded status: docs/modules/ROOT/pages/isolated-projects.adoc.
 */
class IsolatedProjectsNativeTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `the GraalVM native plugin configures and lists its tasks under isolated projects`() {
        val fixture = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"iso-native\"")
            .withBuildScript(
                "plugins {\n    application\n    id(\"dev.daymor.ultimanexus.jvm.gradle.feature.graalvm-native\")\n}"
            )

        val result = fixture.buildIsolated("tasks", "--all")

        assertThat(fixture.isolatedProjectsViolations(result.output)).isEmpty()
        assertThat(result.output).contains("Configuration cache entry stored")
    }
}
