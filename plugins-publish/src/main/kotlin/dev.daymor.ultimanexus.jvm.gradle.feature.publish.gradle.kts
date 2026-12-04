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
import dev.daymor.ultimanexus.jvm.gradle.config.UltimaNexusConfig
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.RemotePublishSigning

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.publish
 *
 * Configures Maven publishing with POM metadata and GPG signing.
 * Sets up publication with proper metadata for Maven Central compatibility.
 *
 * Usage:
 *   plugins {
 *       id("dev.daymor.ultimanexus.jvm.gradle.feature.publish")
 *   }
 *
 * Extension configuration (build.gradle.kts):
 *   publishConfig {
 *       projectUrl.set("https://github.com/example/project")
 *       inceptionYear.set("2025")
 *       licenseName.set("The Apache License, Version 2.0")
 *       licenseUrl.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
 *       developerId.set("developer")
 *       developerName.set("Developer Name")
 *       developerEmail.set("developer@example.com")
 *       developerUrl.set("https://example.com")
 *       developerOrganization.set("Organization")
 *       developerOrganizationUrl.set("https://organization.com")
 *       scmUrl.set("https://github.com/example/project")
 *       scmConnection.set("scm:git:git://github.com/example/project.git")
 *       scmDeveloperConnection.set("scm:git:ssh://github.com/example/project.git")
 *       issuesUrl.set("https://github.com/example/project/issues")
 *   }
 *
 * Gradle properties (gradle.properties):
 *   publish.projectUrl=https://github.com/example/project
 *   publish.inceptionYear=2025
 *   publish.licenseName=The Apache License, Version 2.0
 *   publish.licenseUrl=https://www.apache.org/licenses/LICENSE-2.0.txt
 *   publish.developerId=developer
 *   publish.developerName=Developer Name
 *   publish.developerEmail=developer@example.com
 *   publish.developerUrl=https://example.com
 *   publish.developerOrganization=Organization
 *   publish.developerOrganizationUrl=https://organization.com
 *   publish.scmUrl=https://github.com/example/project
 *   publish.scmConnection=scm:git:git://github.com/example/project.git
 *   publish.scmDeveloperConnection=scm:git:ssh://github.com/example/project.git
 *   publish.issuesUrl=https://github.com/example/project/issues
 *
 * Signing configuration, from the environment or a Gradle property, never a file in the repository:
 *   ORG_GRADLE_PROJECT_signingKey=<armored-private-key>       (or SIGNINGKEY)
 *   ORG_GRADLE_PROJECT_signingPassword=<key-password>         (or SIGNINGPASSWORD)
 *
 * An upload to a remote repository fails before it uploads when no key is configured; publishToMavenLocal
 * signs only when a key is present.
 */

plugins {
    id("dev.daymor.ultimanexus.jvm.gradle.base.identity")
    java
    `maven-publish`
    signing
}

val ultimaNexus = UltimaNexusConfig.get(project)

interface PublishExtension {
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

val publishConfig = extensions.create<PublishExtension>("publishConfig")

publishConfig.projectUrl.conventionFromProperty(project, PropertyKeys.Publish.PROJECT_URL)
publishConfig.inceptionYear.conventionFromProperty(project, PropertyKeys.Publish.INCEPTION_YEAR)
publishConfig.licenseName.conventionFromProperty(project, PropertyKeys.Publish.LICENSE_NAME)
publishConfig.licenseUrl.conventionFromProperty(project, PropertyKeys.Publish.LICENSE_URL)
publishConfig.developerId.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_ID)
publishConfig.developerName.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_NAME)
publishConfig.developerEmail.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_EMAIL)
publishConfig.developerUrl.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_URL)
publishConfig.developerOrganization.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_ORGANIZATION)
publishConfig.developerOrganizationUrl.conventionFromProperty(project, PropertyKeys.Publish.DEVELOPER_ORGANIZATION_URL)
publishConfig.scmUrl.conventionFromProperty(project, PropertyKeys.Publish.SCM_URL)
publishConfig.scmConnection.conventionFromProperty(project, PropertyKeys.Publish.SCM_CONNECTION)
publishConfig.scmDeveloperConnection.conventionFromProperty(project, PropertyKeys.Publish.SCM_DEVELOPER_CONNECTION)
publishConfig.issuesUrl.conventionFromProperty(project, PropertyKeys.Publish.ISSUES_URL)

publishing {
    publications.register<MavenPublication>("mavenJava") {
        from(components["java"])
        versionMapping { allVariants { fromResolutionResult() } }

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
    sign(publishing.publications)
}
RemotePublishSigning.requireKeyForUploads(
    project,
    providers.gradleProperty(PropertyKeys.Publish.SIGNING_KEY).orElse(providers.environmentVariable("SIGNINGKEY"))
)

listOf(
        PublishToMavenRepository::class,
        PublishToMavenLocal::class,
        GenerateMavenPom::class,
        GenerateModuleMetadata::class,
    )
    .forEach { tasks.withType(it) { group = Defaults.TaskGroup.PUBLISHING_OTHER } }

tasks.named("publish") { group = Defaults.TaskGroup.PUBLISHING_OTHER }
