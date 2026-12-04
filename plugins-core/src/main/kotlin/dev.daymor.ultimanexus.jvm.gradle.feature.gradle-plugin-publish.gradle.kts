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
import dev.daymor.ultimanexus.jvm.gradle.config.UltimaNexusConfig
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.RemotePublishSigning
import org.gradle.plugin.compatibility.compatibility

/**
 * Convention plugin for publishing Gradle plugins to the Gradle Plugin Portal.
 *
 * This plugin automatically configures:
 * - Group ID and version from gradle.properties or extra properties
 * - Website and VCS URL from gradle.properties (pluginWebsite, pluginVcsUrl)
 * - Plugin metadata (displayName, description, tags) from gradle.properties
 * - Plugin ID prefix is derived from groupId (dashes removed, trailing dot added)
 *
 * It also makes every Maven publication of the module (the plugin jar and the plugin marker artifacts) valid for
 * Maven Central: POM name, description, url, licence, developer, scm and issue tracker (from the `publish.*`
 * properties), a sources and a javadoc jar (added by the Gradle Plugin Portal plugin), and GPG signing from the
 * `signingKey` / `signingPassword` Gradle properties or the `SIGNINGKEY` / `SIGNINGPASSWORD` environment variables
 * (for example `ORG_GRADLE_PROJECT_signingKey`). Publications are also written, signed, to a local staging
 * repository (`publishAllPublicationsToCentralStagingRepository`, directory from `centralStagingDir`, relative to
 * the build root, default `build/central-staging`) from which one Central Portal bundle is zipped. A publish to
 * any remote repository fails before it uploads when no key is configured. Nothing here runs as part of `build`.
 *
 * Required gradle.properties or shared.properties:
 * ```properties
 * groupId = your.group.id
 * version = latest.release
 * pluginWebsite = https://your-website.com
 * pluginVcsUrl = https://github.com/your/repo
 * pluginTags = java,convention,quality
 *
 * # Per-plugin metadata (suffix is plugin ID after removing prefix)
 * plugin.my-plugin.displayName = My Plugin
 * plugin.my-plugin.description = Does something useful
 * ```
 */
plugins {
    id("com.gradle.plugin-publish")
    signing
}

val ultimaNexus = UltimaNexusConfig.get(project)

ultimaNexus.groupId.orNull?.let { group = it }
ultimaNexus.version.orNull?.let { version = it }

gradlePlugin {
    website = ultimaNexus.pluginWebsite.get()
    vcsUrl = ultimaNexus.pluginVcsUrl.get()

    plugins.configureEach {
        val pluginIdPrefix = ultimaNexus.pluginIdPrefix.get()
        val propertyKey = "plugin." + id.removePrefix(pluginIdPrefix)

        displayName = project.findPropertyOrNull("$propertyKey.displayName")
            ?: error("Missing property: $propertyKey.displayName")
        description = project.findPropertyOrNull("$propertyKey.description")
            ?: error("Missing property: $propertyKey.description")
        tags = ultimaNexus.pluginTags.get()

        val suffix = id.removePrefix(pluginIdPrefix)
        fun listed(key: String) = project.findPropertyOrNull(key)?.split(",")?.map { it.trim() }?.contains(suffix) == true
        compatibility {
            features {
                configurationCache = !listed("configurationCache.incompatiblePlugins")
                isolatedProjects = listed("isolatedProjects.compatiblePlugins")
            }
        }
    }
}

fun optional(key: String): Provider<String> = provider { project.findPropertyOrNull(key) }

publishing {
    repositories.maven {
        name = "centralStaging"
        url = rootProject.layout.projectDirectory
            .dir(project.findPropertyOrNull(PropertyKeys.Publish.CENTRAL_STAGING_DIR) ?: "build/central-staging")
            .asFile.toURI()
    }
    publications.withType<MavenPublication>().configureEach {
        versionMapping {
            allVariants {
                fromResolutionResult()
            }
        }
        pom {
            name.convention(project.name)
            description.convention(
                provider { project.description ?: "Ultima Nexus JVM Gradle convention plugins (${project.name})" }
            )
            inceptionYear.convention(optional(PropertyKeys.Publish.INCEPTION_YEAR))
            url.convention(optional(PropertyKeys.Plugin.WEBSITE))
            licenses {
                license {
                    name = optional(PropertyKeys.Publish.LICENSE_NAME).orElse("The Apache License, Version 2.0")
                    this.url = optional(PropertyKeys.Publish.LICENSE_URL)
                        .orElse("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    distribution = "repo"
                }
            }
            developers {
                developer {
                    id = optional(PropertyKeys.Publish.DEVELOPER_ID)
                    name = optional(PropertyKeys.Publish.DEVELOPER_NAME)
                    email = optional(PropertyKeys.Publish.DEVELOPER_EMAIL)
                    this.url = optional(PropertyKeys.Publish.DEVELOPER_URL)
                }
            }
            scm {
                this.url = optional(PropertyKeys.Publish.SCM_URL)
                connection = optional(PropertyKeys.Publish.SCM_CONNECTION)
                developerConnection = optional(PropertyKeys.Publish.SCM_DEVELOPER_CONNECTION)
            }
            issueManagement {
                system = "GitHub Issues"
                this.url = optional(PropertyKeys.Publish.ISSUES_URL)
            }
        }
    }
}

signing {
    val signingKey = project.findPropertyOrNull(PropertyKeys.Publish.SIGNING_KEY) ?: System.getenv("SIGNINGKEY") ?: ""
    if (signingKey.isNotBlank()) {
        useInMemoryPgpKeys(
            signingKey,
            project.findPropertyOrNull(PropertyKeys.Publish.SIGNING_PASSWORD) ?: System.getenv("SIGNINGPASSWORD") ?: "",
        )
    }
    setRequired(false)
    sign(publishing.publications)
}
RemotePublishSigning.requireKeyForUploads(
    project,
    providers.gradleProperty(PropertyKeys.Publish.SIGNING_KEY).orElse(providers.environmentVariable("SIGNINGKEY"))
)
