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

import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.spring-boot-configuration-processor
 *
 * Generates Spring Boot's configuration metadata (`META-INF/spring-configuration-metadata.json`) for a module
 * declaring `@ConfigurationProperties`, the way the Spring Boot reference documents it for Gradle:
 *
 * - `spring-boot-configuration-processor` on `annotationProcessor`, aligned with the Spring Boot BOM;
 * - `compileJava` takes the processed resources as an input, so an
 *   `META-INF/additional-spring-configuration-metadata.json` — keys the module reads without binding them
 *   (a `@ConditionalOnProperty` switch, say) — is merged into the generated file;
 * - the additional file stays out of the jar, as the Spring Boot plugins do for an application.
 *
 * The metadata gives IDEs completion and documentation for the module's keys, and lets a runtime check tell a
 * mistyped key from a declared one.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     alias(libs.plugins.ultimanexus.jvm.feature.spring.boot.configuration.processor)
 * }
 * ```
 *
 * Version catalog configuration (optional):
 * ```toml
 * [libraries]
 * spring-boot-configuration-processor = { module = "org.springframework.boot:spring-boot-configuration-processor" }
 * ```
 */
plugins {
    java
    id("dev.daymor.ultimanexus.jvm.gradle.base.dependency-rules")
}

val libs: VersionCatalog? = getLibsCatalogOrNull(project)

val springBootBom = libs?.let { getLibraryOrNull(it, "spring-boot-dependencies") }
    ?: Fallbacks.SPRING_BOOT_BOM
val configurationProcessor = libs?.let { getLibraryOrNull(it, "spring-boot-configuration-processor") }
    ?: Fallbacks.SPRING_BOOT_CONFIGURATION_PROCESSOR

dependencies {
    add("annotationProcessor", platform(springBootBom))
    add("annotationProcessor", configurationProcessor)
}

tasks.named<JavaCompile>("compileJava") {
    inputs.files(tasks.named("processResources")).withPropertyName("processedResources")
}

tasks.named<Jar>("jar") {
    exclude("META-INF/additional-spring-configuration-metadata.json")
}
