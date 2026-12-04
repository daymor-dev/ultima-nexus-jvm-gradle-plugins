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
 * Convention plugin for dependency analysis in the root project.
 *
 * This plugin applies dependency-analysis-gradle-plugin to the root project
 * and configures it to fail the build on any dependency issues.
 *
 * Global exclusions: the JUnit artefacts useJUnitJupiter() adds in Gradle's test suite DSL, and the
 * Spring Boot configuration processor, which claims @Configuration without generating anything for it.
 *
 * Source sets: analysis covers `main` and `test` only. Every other source set a subproject declares
 * (integration, functional, performance, ahead-of-time and so on) is ignored, because analysing each one's
 * classpath is the slowest part of the gate and its advice is rarely acted on. Opt more source sets in with
 * `dependencyAnalysis.includeSourceSets=integrationTest,functionalTest` in gradle.properties. The ignore is
 * declared by the per-project `check.dependencies` plugin in each project's own `dependencyAnalysis` extension
 * (this root plugin touches no subproject, as Isolated Projects requires); a subproject that applies the
 * analysis plugin without `check.dependencies` analyses all its source sets.
 *
 * For subproject dependency analysis with lifecycle task integration,
 * use the dependencies plugin instead.
 */
plugins {
    base
    id("com.autonomousapps.dependency-analysis")
}

dependencyAnalysis {
    issues {
        all {
            onAny { severity("fail") }
            onUnusedDependencies {
                exclude("org.junit.jupiter:junit-jupiter")
            }
            onUsedTransitiveDependencies {
                exclude("org.junit.jupiter:junit-jupiter-api")
                exclude("org.junit.jupiter:junit-jupiter-params")
                exclude("org.junit.platform:junit-platform-commons")
                exclude("org.opentest4j:opentest4j")
                exclude("org.springframework.boot:spring-boot-configuration-processor")
            }
        }
    }
}

