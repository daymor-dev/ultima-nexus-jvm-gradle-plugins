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
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.RemotePublishSigning
import org.gradle.api.publish.maven.tasks.AbstractPublishToMaven
import org.gradle.plugins.signing.Sign

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.publish-multiplatform
 *
 * Configures Maven publishing for a Kotlin Multiplatform library: POM metadata
 * on every publication and GPG signing, matching what `feature.publish` does
 * for a plain JVM library.
 *
 * It exists as a separate plugin because the two cannot share one
 * implementation. `feature.publish` applies the `java` plugin and registers a
 * single `mavenJava` publication from `components["java"]`. A multiplatform
 * project has no such component — the Kotlin plugin creates one publication per
 * target plus a root one, automatically — so applying the JVM publish plugin to
 * a multiplatform module would either fail or publish an artefact missing every
 * platform but one.
 *
 * This plugin therefore configures the publications the Kotlin plugin already
 * made, rather than registering its own.
 *
 * Reads the same `publish.*` Gradle properties as `feature.publish`, so a build
 * configures both the same way.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-multiplatform")
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-multiplatform")
 * }
 * ```
 */

plugins {
    id("dev.daymor.ultimanexus.jvm.gradle.base.identity")
    `maven-publish`
    signing
}

interface MultiplatformPublishExtension {
    val projectUrl: Property<String>
    val inceptionYear: Property<String>
    val licenseName: Property<String>
    val licenseUrl: Property<String>
    val developerId: Property<String>
    val developerName: Property<String>
    val developerEmail: Property<String>
    val developerUrl: Property<String>
    val developerOrganization: Property<String>
    val developerOrganizationUrl: Property<String>
    val scmUrl: Property<String>
    val scmConnection: Property<String>
    val scmDeveloperConnection: Property<String>
    val issuesUrl: Property<String>
}

val publishConfig = extensions.create<MultiplatformPublishExtension>("multiplatformPublishConfig")

publishConfig.projectUrl.conventionFromProperty(project, PropertyKeys.Publish.PROJECT_URL)
publishConfig.inceptionYear.conventionFromProperty(project, PropertyKeys.Publish.INCEPTION_YEAR)
publishConfig.licenseName.conventionFromProperty(project, PropertyKeys.Publish.LICENSE_NAME)
publishConfig.licenseUrl.conventionFromProperty(project, PropertyKeys.Publish.LICENSE_URL)
publishConfig.developerId.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_ID)
publishConfig.developerName.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_NAME)
publishConfig.developerEmail.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_EMAIL)
publishConfig.developerUrl.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_URL)
publishConfig.developerOrganization.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_ORGANIZATION)
publishConfig.developerOrganizationUrl.conventionFromProperty(
    project,
    PropertyKeys.Publish.DEVELOPER_ORGANIZATION_URL,
)
publishConfig.scmUrl.conventionFromProperty(project, PropertyKeys.Publish.SCM_URL)
publishConfig.scmConnection.conventionFromProperty(project, PropertyKeys.Publish.SCM_CONNECTION)
publishConfig.scmDeveloperConnection.conventionFromProperty(project, PropertyKeys.Publish.SCM_DEVELOPER_CONNECTION)
publishConfig.issuesUrl.conventionFromProperty(project, PropertyKeys.Publish.ISSUES_URL)

val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier = "javadoc"
    from(resources.text.fromString("API documentation: see the project page.\n").asFile()) { rename { "README.md" } }
}

publishing.publications.withType<MavenPublication>().configureEach {
    artifact(javadocJar)
    pom {
        name = project.name
        description = provider { project.description }
        inceptionYear = publishConfig.inceptionYear
        url = publishConfig.projectUrl

        licenses {
            license {
                name = publishConfig.licenseName.orElse("The Apache License, Version 2.0")
                this.url = publishConfig.licenseUrl.orElse("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution = "repo"
            }
        }
        developers {
            developer {
                id = publishConfig.developerId
                name = publishConfig.developerName
                email = publishConfig.developerEmail
                this.url = publishConfig.developerUrl
                organization = publishConfig.developerOrganization
                organizationUrl = publishConfig.developerOrganizationUrl
            }
        }
        scm {
            this.url = publishConfig.scmUrl
            connection = publishConfig.scmConnection
            developerConnection = publishConfig.scmDeveloperConnection
        }
        issueManagement {
            system = "GitHub Issues"
            this.url = publishConfig.issuesUrl
        }
    }
}

signing {
    val signingKey = project.findPropertyOrNull(PropertyKeys.Publish.SIGNING_KEY) ?: System.getenv("SIGNINGKEY") ?: ""
    if (signingKey.isNotBlank()) {
        useInMemoryPgpKeys(
            signingKey,
            project.findPropertyOrNull(PropertyKeys.Publish.SIGNING_PASSWORD)
                ?: System.getenv("SIGNINGPASSWORD")
                ?: "",
        )
    }
    setRequired(false)
}
RemotePublishSigning.requireKeyForUploads(
    project,
    providers.gradleProperty(PropertyKeys.Publish.SIGNING_KEY).orElse(providers.environmentVariable("SIGNINGKEY"))
)

publishing.publications.withType<MavenPublication>().configureEach {
    signing.sign(this)
}

tasks.withType<AbstractPublishToMaven>().configureEach { dependsOn(tasks.withType<Sign>()) }

listOf(
        PublishToMavenRepository::class,
        PublishToMavenLocal::class,
        GenerateMavenPom::class,
        GenerateModuleMetadata::class,
    )
    .forEach { tasks.withType(it) { group = Defaults.TaskGroup.PUBLISHING_OTHER } }

tasks.named("publish") { group = Defaults.TaskGroup.PUBLISHING_OTHER }
