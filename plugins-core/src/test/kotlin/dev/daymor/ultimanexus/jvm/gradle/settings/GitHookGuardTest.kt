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

package dev.daymor.ultimanexus.jvm.gradle.settings

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class GitHookGuardTest {

    @TempDir
    lateinit var hooksDir: File

    private fun hook(name: String, text: String) = File(hooksDir, name).also { it.writeText(text) }

    @Test
    fun `a hook without the marker is foreign`() {
        assertThat(GitHookGuard.isForeign(hook("pre-commit", "#!/bin/sh\necho mine\n"))).isTrue()
    }

    @Test
    fun `a hook carrying the marker is ours`() {
        val ours = hook("pre-commit", "#!/bin/sh\necho x\n${GitHookGuard.MARKER}\n")

        assertThat(GitHookGuard.isForeign(ours)).isFalse()
    }

    @Test
    fun `an absent hook is not foreign and is not backed up`() {
        assertThat(GitHookGuard.isForeign(File(hooksDir, "pre-commit"))).isFalse()
        assertThat(GitHookGuard.backUpIfForeign(File(hooksDir, "pre-commit"))).isNull()
    }

    @Test
    fun `a foreign hook is moved to a backup with its content intact`() {
        val mine = hook("pre-commit", "#!/bin/sh\necho mine\n")

        val backup = GitHookGuard.backUpIfForeign(mine)

        assertThat(mine).doesNotExist()
        assertThat(backup).isEqualTo(File(hooksDir, "pre-commit.bak"))
        assertThat(backup!!.readText()).isEqualTo("#!/bin/sh\necho mine\n")
    }

    @Test
    fun `an existing backup is never overwritten`() {
        hook("pre-commit.bak", "oldest")
        hook("pre-commit.bak.1", "older")
        val mine = hook("pre-commit", "newest")

        val backup = GitHookGuard.backUpIfForeign(mine)

        assertThat(backup).isEqualTo(File(hooksDir, "pre-commit.bak.2"))
        assertThat(File(hooksDir, "pre-commit.bak").readText()).isEqualTo("oldest")
        assertThat(File(hooksDir, "pre-commit.bak.1").readText()).isEqualTo("older")
        assertThat(backup!!.readText()).isEqualTo("newest")
    }

    @Test
    fun `a hook of ours is left in place`() {
        val ours = hook("pre-commit", "#!/bin/sh\n${GitHookGuard.MARKER}\n")

        assertThat(GitHookGuard.backUpIfForeign(ours)).isNull()
        assertThat(ours).exists()
    }

    @Test
    fun `protect backs up only the named foreign hooks and logs each`() {
        hook("pre-commit", "mine")
        hook("pre-push", "${GitHookGuard.MARKER}\n")
        hook("commit-msg", "unmanaged")
        val messages = mutableListOf<String>()

        GitHookGuard.protect(hooksDir, listOf("pre-commit", "pre-push"), messages::add)

        assertThat(File(hooksDir, "pre-commit.bak")).exists()
        assertThat(File(hooksDir, "pre-push")).exists()
        assertThat(File(hooksDir, "commit-msg")).exists()
        assertThat(messages).hasSize(1)
        assertThat(messages.single()).contains("pre-commit").contains("pre-commit.bak")
    }

    @Test
    fun `protect tolerates a missing hooks directory`() {
        GitHookGuard.protect(File(hooksDir, "absent"), listOf("pre-commit")) { }
    }
}
