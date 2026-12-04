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

import dev.daymor.ultimanexus.jvm.gradle.util.CentralBundles

tasks.register("build") {
    group = "composite"
    description = "Build all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":build") })
}

tasks.register("test") {
    group = "composite"
    description = "Test all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":test") })
}

tasks.register("check") {
    group = "composite"
    description = "Run checks on all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":check") })
}

tasks.register("validate") {
    group = "composite"
    description = "Validate plugins in all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":validatePlugins") })
}

tasks.register("clean") {
    group = "composite"
    description = "Clean all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":clean") })
}

tasks.register("publish") {
    group = "composite"
    description = "Publish all included builds to the Gradle Plugin Portal (publishPlugins)"
    dependsOn(gradle.includedBuilds.map { it.task(":publishPlugins") })
}

val centralStaging = layout.buildDirectory.dir("central-staging")

tasks.register<Delete>("cleanCentralStaging") {
    group = "composite"
    description = "Delete the Maven Central staging directory"
    delete(centralStaging)
}

tasks.register("publishToCentralStaging") {
    group = "composite"
    description = "Write the signed publications of all included builds to build/central-staging (needs signingKey)"
    dependsOn(gradle.includedBuilds.map { it.task(":publishAllPublicationsToCentralStagingRepository") })
}

val bundleVersion = providers.fileContents(layout.projectDirectory.file("gradle/shared.properties")).asText.map { text ->
    text.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("version") }
        ?.substringAfter('=')?.trim().orEmpty()
}

CentralBundles.register(project, fileTree(centralStaging), name = "centralBundle", onlyVersion = bundleVersion.get()).configure {
    description = "Zip the staged publications of this version into the Maven Central Portal bundle(s)"
    dependsOn("publishToCentralStaging")
}

tasks.register("testClasses") {
    group = "composite"
    description = "Compile test classes for all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":testClasses") })
}

tasks.register("classes") {
    group = "composite"
    description = "Compile classes for all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":classes") })
}

tasks.register("assemble") {
    group = "composite"
    description = "Assemble all included builds"
    dependsOn(gradle.includedBuilds.map { it.task(":assemble") })
}

tasks.register("publishToMavenLocal") {
    group = "composite"
    description = "Publish all included builds to Maven Local"
    dependsOn(gradle.includedBuilds.map { it.task(":publishToMavenLocal") })
}
