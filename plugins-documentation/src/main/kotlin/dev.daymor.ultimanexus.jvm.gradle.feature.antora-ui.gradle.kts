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


import com.github.gradle.node.npm.task.NpxTask
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults

/**
 * Feature plugin for Antora UI bundle generation.
 * Provides tasks for building, previewing, and packaging
 * Antora UI bundles using Gulp. Every Gulp task installs the npm
 * dependencies first, so a clean checkout builds without manual steps.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     alias(libs.plugins.ultimanexus.jvm.feature.antora.ui)
 * }
 * ```
 */
plugins { id("com.github.node-gradle.node") }

node {
    workDir.set(layout.buildDirectory.dir("node/nodejs"))
    npmWorkDir.set(layout.buildDirectory.dir("node/npm"))
    yarnWorkDir.set(layout.buildDirectory.dir("node/yarn"))
    pnpmWorkDir.set(layout.buildDirectory.dir("node/pnpm"))
}

tasks.withType<NpxTask>().configureEach { dependsOn(tasks.named("npmInstall")) }

tasks.register<NpxTask>("antoraUIBundle") {
    group = Defaults.TaskGroup.DOCUMENTATION
    command.set("gulp")
    args.set(listOf("bundle"))
}

tasks.register<NpxTask>("antoraUIBundleKeepPreview") {
    group = Defaults.TaskGroup.DOCUMENTATION
    command.set("gulp")
    args.set(listOf("bundle:pack"))
}

tasks.register<NpxTask>("antoraUIPreview") {
    group = Defaults.TaskGroup.DOCUMENTATION
    command.set("gulp")
    args.set(listOf("preview:build"))
}
