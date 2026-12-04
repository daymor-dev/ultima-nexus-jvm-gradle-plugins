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

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.publish-java
 *
 * Configures Java projects for publishing with sources and javadoc jars.
 * Applies the base publish plugin and adds standard Java publishing artifacts.
 *
 * Usage:
 *   plugins {
 *       id("dev.daymor.ultimanexus.jvm.gradle.feature.publish-java")
 *   }
 *
 * This plugin automatically:
 * - Applies the base publish plugin
 * - Generates sources JAR
 * - Generates javadoc JAR
 *
 * A module without Java or Kotlin sources (a starter or bundle that only carries dependencies) gets a
 * placeholder README in its sources jar and in its javadoc jar, because Maven Central requires both jars and
 * there is nothing to document. A module with sources runs javadoc as usual, and a javadoc error stays an error.
 *
 * No additional configuration is required. For publishing metadata configuration,
 * see the publish plugin documentation.
 */

import dev.daymor.ultimanexus.jvm.gradle.util.PlaceholderJarContentTask

plugins { id("dev.daymor.ultimanexus.jvm.gradle.feature.publish") }

java {
    withSourcesJar()
    withJavadocJar()
}

val mainSources = project.the<SourceSetContainer>().named("main").map { it.allSource }
val sourcesPlaceholder = tasks.register<PlaceholderJarContentTask>("sourcesPlaceholder") {
    sources.from(mainSources)
    text = "This artifact has no Java or Kotlin sources: it only carries dependencies."
    outputDirectory = layout.buildDirectory.dir("generated/sources-placeholder")
}

val documentedTypes = project.the<SourceSetContainer>().named("main").map {
    it.allJava.matching { exclude("**/package-info.java", "**/module-info.java") }
}
run {
    val hasTypes = documentedTypes.map { !it.isEmpty }
    tasks.named<Javadoc>("javadoc") { onlyIf("the module declares a type to document") { hasTypes.get() } }
}

val javadocPlaceholder = tasks.register<PlaceholderJarContentTask>("javadocPlaceholder") {
    sources.from(documentedTypes)
    text = "This artifact has no Java API to document: it has no Java sources and only carries dependencies."
    outputDirectory = layout.buildDirectory.dir("generated/javadoc-placeholder")
}

tasks {
    named<Jar>("sourcesJar") {
        group = null
        from(sourcesPlaceholder)
    }
    named<Jar>("javadocJar") {
        group = null
        from(javadocPlaceholder)
    }
}
