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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.settings.ProjectLifecycleActions
import dev.daymor.ultimanexus.jvm.gradle.settings.RegisterCentralBundles
import nmcp.NmcpSettings

/**
 * Settings plugin for publishing multi-module projects to Maven Central.
 * Automatically aggregates all projects that apply the publish plugin.
 *
 * Usage in settings.gradle.kts:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-maven-central") version "latest.release"
 * }
 * ```
 *
 * Configuration (gradle.properties):
 * ```properties
 * mavenCentralUsername=<your-token-username>
 * mavenCentralPassword=<your-token-password>
 * ```
 *
 * Or environment variables:
 * ```
 * MAVENCENTRALUSERNAME=<your-token-username>
 * MAVENCENTRALPASSWORD=<your-token-password>
 * ```
 *
 * The upload waits for a manual release in the Portal (publishingType USER_MANAGED); set the Gradle property
 * mavenCentralPublishingType=AUTOMATIC to release as soon as validation passes.
 *
 * Publish command (one bundle, at most 1 GB; larger builds fail early with a pointer to the task below):
 *   ./gradlew publishAggregationToCentralPortal
 *
 * Large builds (Maven Central accepts at most 1 GB per bundle): `./gradlew centralBundles` splits the publications
 * into bundles of at most 900 MB (Gradle property centralBundleMaxMegabytes, at most 1000), in dependency order, in
 * build/central-bundles (central-bundle-<i>-of-<n>.zip, central-bundles.txt and upload-central-bundles.sh, which
 * uploads them in order and waits for each to be VALIDATED).
 */
plugins {
    id("com.gradleup.nmcp.settings")
}

dependencyResolutionManagement.repositories.mavenCentral()

fun credential(property: String, environment: String): String? =
    providers.gradleProperty(property).orElse(providers.environmentVariable(environment)).orNull

extensions.configure<NmcpSettings>("nmcpSettings") {
    centralPortal {
        username = credential(PropertyKeys.Publish.MAVEN_CENTRAL_USERNAME, "MAVENCENTRALUSERNAME")
        password = credential(PropertyKeys.Publish.MAVEN_CENTRAL_PASSWORD, "MAVENCENTRALPASSWORD")
        publishingType = providers.gradleProperty(PropertyKeys.Publish.PUBLISHING_TYPE).getOrElse("USER_MANAGED")
    }
}

gradle.lifecycle.afterProject(
    ProjectLifecycleActions.GroupTasks(
        prefixes = listOf("publishAllPublicationsTo"),
        names = listOf("publishAggregationToCentralSnapshots"),
        group = Defaults.TaskGroup.PUBLISHING_OTHER
    )
)

gradle.lifecycle.afterProject(RegisterCentralBundles())
