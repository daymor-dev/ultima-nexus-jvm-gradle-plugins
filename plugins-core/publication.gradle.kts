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

import org.gradle.plugins.signing.SigningExtension

/**
 * Maven Central metadata, signing and the staging repository for `plugins-core` itself.
 *
 * `plugins-core` cannot apply its own convention plugin (`feature.gradle-plugin-publish`, which it provides to every
 * other module), so this script applies the same configuration with plain Gradle API. Keep the two in step: the
 * property keys and behaviour are identical (see the KDoc of that plugin).
 */

apply(plugin = "signing")

fun optional(key: String): Provider<String> = provider { findProperty(key)?.toString() }

configure<PublishingExtension> {
    repositories.maven {
        name = "centralStaging"
        url = rootProject.layout.projectDirectory
            .dir(optional("centralStagingDir").getOrElse("build/central-staging"))
            .asFile.toURI()
    }
    publications.withType<MavenPublication>().configureEach {
        versionMapping { allVariants { fromResolutionResult() } }
        pom {
            name.convention(project.name)
            description.convention(
                provider { project.description ?: "Ultima Nexus JVM Gradle convention plugins (${project.name})" }
            )
            inceptionYear.convention(optional("publish.inceptionYear"))
            url.convention(optional("pluginWebsite"))
            licenses {
                license {
                    name = optional("publish.licenseName").orElse("The Apache License, Version 2.0")
                    this.url = optional("publish.licenseUrl").orElse("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    distribution = "repo"
                }
            }
            developers {
                developer {
                    id = optional("publish.developerId")
                    name = optional("publish.developerName")
                    email = optional("publish.developerEmail")
                    this.url = optional("publish.developerUrl")
                }
            }
            scm {
                this.url = optional("publish.scmUrl")
                connection = optional("publish.scmConnection")
                developerConnection = optional("publish.scmDeveloperConnection")
            }
            issueManagement {
                system = "GitHub Issues"
                this.url = optional("publish.issuesUrl")
            }
        }
    }
}

val signingKey = optional("signingKey").orElse(providers.environmentVariable("SIGNINGKEY"))

configure<SigningExtension> {
    val key = signingKey.getOrElse("")
    if (key.isNotBlank()) {
        useInMemoryPgpKeys(key, optional("signingPassword").orElse(providers.environmentVariable("SIGNINGPASSWORD")).getOrElse(""))
    }
    setRequired(false)
    sign(extensions.getByType<PublishingExtension>().publications)
}

run {
    val hasKey = signingKey.map { it.isNotBlank() }.orElse(false)
    val message =
        "Publishing to a remote repository requires signing, but no signing key is configured: set the Gradle " +
            "property signingKey (or the environment variable SIGNINGKEY) and its password."
    tasks.withType<PublishToMavenRepository>().configureEach {
        doFirst {
            check(hasKey.get()) { message }
        }
    }
}
