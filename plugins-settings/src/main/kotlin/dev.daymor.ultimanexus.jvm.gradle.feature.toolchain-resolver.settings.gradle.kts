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

/**
 * Settings plugin: dev.daymor.ultimanexus.jvm.gradle.feature.toolchain-resolver
 *
 * Lets Gradle download a JDK when the machine has none matching what a module asks
 * for, instead of failing with a message naming a version the reader cannot install
 * from the build.
 *
 * Without a resolver, a declared Java toolchain is a filter over the JDKs already on
 * the machine: `jvmToolchain(17)` on a host carrying only a JDK 25 fails, and the only
 * remedy is installing one by hand. Auto-provisioning only runs when detection finds
 * nothing suitable, so on a machine that already has the right JDK this plugin changes
 * nothing and downloads nothing.
 *
 * This matters beyond convenience in one specific case. The Android Gradle plugin runs
 * `jlink` over Android's `core-for-system-modules.jar` to build the desugaring system
 * image, and on a GraalVM JDK that fails: GraalVM's `java.base` requires
 * `jdk.internal.vm.ci`, which that jar does not supply. A machine whose only JDK is
 * GraalVM therefore cannot assemble an Android APK at all. With a resolver in place the
 * Android modules' toolchain resolves to a downloaded standard JDK and the build
 * proceeds, so "install a second JDK by hand" stops being a prerequisite.
 *
 * Configuration via gradle.properties:
 * ```properties
 * # Opt out when a build must never reach the network for a JDK, for example an
 * # air-gapped CI image that provisions its own toolchains.
 * ultimaNexusJvm.toolchain.autoProvision=false
 * ```
 *
 * Usage in settings.gradle.kts:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.toolchain-resolver")
 * }
 * ```
 */

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

val foojayRepositoryName = "foojay-resolver"

if (providers.gradleProperty(PropertyKeys.Toolchain.AUTO_PROVISION).orNull?.toBoolean() == false) {
    toolchainManagement {
        jvm {
            javaRepositories.remove(foojayRepositoryName)
        }
    }
}
