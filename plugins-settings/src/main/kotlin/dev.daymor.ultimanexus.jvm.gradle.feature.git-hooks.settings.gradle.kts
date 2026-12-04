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

import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.settings.GitHookGuard

/**
 * Settings plugin for Git pre-commit hooks.
 * Configures pre-commit hooks to run qualityCheck task before each commit.
 *
 * Features:
 *   - Automatically installs Git pre-commit hooks
 *   - Runs qualityCheck task on every commit
 *   - Ensures code quality before commits reach the repository
 *
 * Usage in settings.gradle.kts:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.git-hooks") version "latest.release"
 * }
 * ```
 *
 * The hook runs:
 *   ./gradlew qualityCheck
 * unless the gradle property `gitHooks.preCommitScript` names a script (relative to the settings
 * directory), which is then installed as the hook instead — for a build too large to gate whole on
 * every commit, a script can gate only the projects owning the staged files.
 *
 * Optionally, the gradle property `gitHooks.prePushScript` names a script (relative to the settings
 * directory) that is installed as the pre-push hook, e.g. one running `./gradlew qualityCheck`
 * before anything leaves the machine. No pre-push hook is installed when it is unset.
 *
 * Every hook the plugin generates ends with a marker comment (`GitHookGuard.MARKER`). A hook carrying it
 * is the plugin's own and is refreshed automatically whenever its content changes (for example a changed
 * script). An existing hook without the marker (hand-written, or installed by another tool) is never
 * overwritten: it is first moved to `<hook>.bak` (`<hook>.bak.1`, `<hook>.bak.2`, ... when a backup already
 * exists, so an older backup is never lost) and a lifecycle message names the backup.
 *
 * Note: The hook is installed when Gradle syncs. If the qualityCheck task
 * fails, the commit is aborted. To bypass temporarily (not recommended):
 *   git commit --no-verify
 *
 * Requires: Git repository initialized in the project root.
 */
plugins { id("org.danilopianini.gradle-pre-commit-git-hooks") }

val preCommitScript = providers.gradleProperty(PropertyKeys.GitHooks.PRE_COMMIT_SCRIPT).orNull
val prePushScript = providers.gradleProperty(PropertyKeys.GitHooks.PRE_PUSH_SCRIPT).orNull

val managedHooks = listOfNotNull("pre-commit", prePushScript?.let { "pre-push" })

gitHooks {
    preCommit {
        if (preCommitScript == null) {
            tasks("qualityCheck")
        } else {
            from(settingsDir.resolve(preCommitScript))
        }
        appendScript { GitHookGuard.MARKER }
    }
    if (prePushScript != null) {
        hook("pre-push") {
            from(settingsDir.resolve(prePushScript))
            appendScript { GitHookGuard.MARKER }
        }
    }
    GitHookGuard.protect(repoRoot.resolve(".git/hooks"), managedHooks) { logger.lifecycle(it) }
    createHooks(overwriteExisting = true)
}
