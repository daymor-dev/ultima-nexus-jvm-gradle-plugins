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

package dev.daymor.ultimanexus.jvm.gradle.util

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ProjectDiscoveryTest {

    @TempDir
    lateinit var root: File

    private fun dir(path: String, vararg files: Pair<String, String>) {
        val d = File(root, path).apply { mkdirs() }
        files.forEach { (name, content) -> File(d, name).writeText(content) }
    }

    @Test
    fun `scan returns sorted relative paths of directories holding the marker`() {
        dir("b", "build.gradle.kts" to "")
        dir("a", "build.gradle.kts" to "")
        dir("empty")

        val result = ProjectDiscovery.scan(root, 1, "build.gradle.kts", emptyList(), null, false)

        assertThat(result).containsExactly("a", "b")
    }

    @Test
    fun `scan skips hidden directories, excluded patterns and the root, and honours depth`() {
        dir(".claude/wt", "build.gradle.kts" to "")
        dir("build", "build.gradle.kts" to "")
        dir("deep/inner", "build.gradle.kts" to "")
        File(root, "build.gradle.kts").writeText("")

        assertThat(ProjectDiscovery.scan(root, 1, "build.gradle.kts", listOf("build"), null, false)).isEmpty()
        assertThat(ProjectDiscovery.scan(root, 2, "build.gradle.kts", listOf("build"), null, false))
            .containsExactly("deep${File.separator}inner")
    }

    @Test
    fun `scan applies the name prefix`() {
        dir("app-one", "settings.gradle.kts" to "")
        dir("lib-two", "settings.gradle.kts" to "")

        assertThat(ProjectDiscovery.scan(root, 1, "settings.gradle.kts", emptyList(), "app-", false))
            .containsExactly("app-one")
    }

    @Test
    fun `platform detection by name, property and build file content`() {
        dir("bom", "build.gradle.kts" to "")
        dir("p1", "build.gradle.kts" to "", "gradle.properties" to "projectType=platform")
        dir("p2", "build.gradle.kts" to "plugins { `java-platform` }")
        dir("plain", "build.gradle.kts" to "plugins { java }")

        assertThat(ProjectDiscovery.scan(root, 1, "build.gradle.kts", emptyList(), null, true))
            .containsExactly("bom", "p1", "p2")
    }

    @Test
    fun `build file mention scan finds a pattern and ignores hidden directories`() {
        dir(".claude/wt", "build.gradle.kts" to "feature.publish")
        dir("app", "build.gradle.kts" to "plugins { java }")

        assertThat(ProjectDiscovery.buildFilesMention(root, 2, listOf("feature.publish"))).isFalse()

        dir("lib", "build.gradle.kts" to "id(\"x.feature.publish\")")

        assertThat(ProjectDiscovery.buildFilesMention(root, 2, listOf("feature.publish"))).isTrue()
    }
}
