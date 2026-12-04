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
import dev.daymor.ultimanexus.jvm.gradle.settings.GitHookGuard
import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class GitHooksPluginTest {

    @TempDir
    lateinit var tempDir: File

    private val hooksDir get() = File(tempDir, ".git/hooks")

    private fun project(vararg properties: Pair<String, String>): GradleProjectFixture {
        hooksDir.mkdirs()
        return GradleProjectFixture(tempDir)
            .withSettings(
                """
                plugins {
                    id("${PluginIds.Feature.GIT_HOOKS}")
                }
                rootProject.name = "consumer"
                """.trimIndent()
            )
            .withProperties(*properties)
    }

    private fun script(name: String, body: String) {
        File(tempDir, name).apply {
            parentFile.mkdirs()
            writeText("#!/bin/sh\n$body\n")
        }
    }

    @Test
    fun `without a pre-push script only the default pre-commit hook is installed`() {
        project().help()

        assertThat(File(hooksDir, "pre-commit").readText()).contains("qualityCheck")
        assertThat(File(hooksDir, "pre-push")).doesNotExist()
    }

    @Test
    fun `a configured pre-push script is installed as the pre-push hook`() {
        script("scripts/pre-push.sh", "./gradlew qualityCheck")

        project("gitHooks.prePushScript" to "scripts/pre-push.sh").help()

        assertThat(File(hooksDir, "pre-push").readText()).contains("./gradlew qualityCheck")
        assertThat(File(hooksDir, "pre-commit").readText()).contains("qualityCheck")
    }

    @Test
    fun `a changed pre-push script replaces the installed hook`() {
        script("scripts/pre-push.sh", "echo first")
        val fixture = project("gitHooks.prePushScript" to "scripts/pre-push.sh")
        fixture.help()
        assertThat(File(hooksDir, "pre-push").readText()).contains("echo first")

        script("scripts/pre-push.sh", "echo second")
        fixture.help()

        assertThat(File(hooksDir, "pre-push").readText()).contains("echo second").doesNotContain("echo first")
    }

    @Test
    fun `a changed pre-commit script replaces the installed hook`() {
        script("scripts/pre-commit.sh", "echo first")
        val fixture = project("gitHooks.preCommitScript" to "scripts/pre-commit.sh")
        fixture.help()

        script("scripts/pre-commit.sh", "echo second")
        fixture.help()

        assertThat(File(hooksDir, "pre-commit").readText()).contains("echo second").doesNotContain("echo first")
    }

    @Test
    fun `a generated hook carries the ownership marker`() {
        project().help()

        assertThat(File(hooksDir, "pre-commit").readText()).contains(GitHookGuard.MARKER)
    }

    @Test
    fun `a hand-written pre-commit hook survives as a backup and is replaced by the generated one`() {
        hooksDir.mkdirs()
        File(hooksDir, "pre-commit").writeText("#!/bin/sh\necho hand-written\n")

        val result = project().help()

        assertThat(File(hooksDir, "pre-commit.bak").readText()).isEqualTo("#!/bin/sh\necho hand-written\n")
        assertThat(File(hooksDir, "pre-commit").readText()).contains("qualityCheck").doesNotContain("echo hand-written")
        assertThat(result.output).contains("pre-commit.bak")
    }

    @Test
    fun `a hand-written pre-push hook is backed up before a configured script is installed`() {
        hooksDir.mkdirs()
        script("scripts/pre-push.sh", "echo configured")
        File(hooksDir, "pre-push").writeText("#!/bin/sh\necho hand-written\n")

        project("gitHooks.prePushScript" to "scripts/pre-push.sh").help()

        assertThat(File(hooksDir, "pre-push.bak").readText()).contains("hand-written")
        assertThat(File(hooksDir, "pre-push").readText()).contains("echo configured")
    }

    @Test
    fun `an older backup is never overwritten by a later hand-written hook`() {
        hooksDir.mkdirs()
        File(hooksDir, "pre-commit.bak").writeText("oldest")
        File(hooksDir, "pre-commit").writeText("#!/bin/sh\necho newer\n")

        project().help()

        assertThat(File(hooksDir, "pre-commit.bak").readText()).isEqualTo("oldest")
        assertThat(File(hooksDir, "pre-commit.bak.1").readText()).contains("newer")
    }

    @Test
    fun `a hook the plugin generated is refreshed without a backup`() {
        val fixture = project()
        fixture.help()

        script("scripts/pre-commit.sh", "echo scripted")
        project("gitHooks.preCommitScript" to "scripts/pre-commit.sh").help()

        assertThat(File(hooksDir, "pre-commit").readText()).contains("echo scripted").contains(GitHookGuard.MARKER)
        assertThat(File(hooksDir, "pre-commit.bak")).doesNotExist()
    }

    @Test
    fun `running twice leaves the generated hook and creates no backup`() {
        val fixture = project()
        fixture.help()
        fixture.help()

        assertThat(File(hooksDir, "pre-commit").readText()).contains(GitHookGuard.MARKER)
        assertThat(File(hooksDir, "pre-commit.bak")).doesNotExist()
    }
}
