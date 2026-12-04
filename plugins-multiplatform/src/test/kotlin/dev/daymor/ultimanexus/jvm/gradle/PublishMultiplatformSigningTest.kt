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
 * A multiplatform module publishes one publication per target plus a root one, and they share a single javadoc jar.
 * Without an ordering Gradle fails the publish with "implicit dependency" between a publish task and another
 * publication's signing task, so every publish task has to run after every signing task.
 */
class PublishMultiplatformSigningTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `every publication is published after every publication is signed`() {
        val result = GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"signed-kmp\"")
            .withProperties("ultimaNexusJvm.multiplatform.targets" to "jvm,wasmJs")
            .withBuildScript(
                """
                plugins {
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform")
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-multiplatform")
                }
                group = "example"
                version = "1.0"
                """.trimIndent()
            )
            .runner("publishToMavenLocal", "--dry-run", "-PsigningKey=dry-run-only")
            .build()

        val order = result.output.lines().map { it.trim() }.filter { it.startsWith(":") }.map { it.substringBefore(" ") }
        val lastSignature = order.indexOfLast { it.startsWith(":sign") && it.endsWith("Publication") }
        val firstPublish = order.indexOfFirst { it.startsWith(":publish") && it.endsWith("PublicationToMavenLocal") }

        assertThat(lastSignature).describedAs("signing tasks in the plan: %s", order).isGreaterThanOrEqualTo(0)
        assertThat(firstPublish).describedAs("publish tasks in the plan: %s", order).isGreaterThan(lastSignature)
    }
}
