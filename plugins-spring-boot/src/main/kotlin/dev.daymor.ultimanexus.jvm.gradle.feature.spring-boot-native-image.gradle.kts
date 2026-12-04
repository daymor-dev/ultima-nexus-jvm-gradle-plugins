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

import org.springframework.boot.gradle.tasks.bundling.BootBuildImage

/** The buildpack variable carrying extra arguments to the native-image compiler. */
val NATIVE_IMAGE_ARGUMENTS_ENV = "BP_NATIVE_IMAGE_BUILD_ARGUMENTS"

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.spring-boot-native-image
 *
 * Packages the application as a GraalVM native-image container, starting in
 * tens of milliseconds instead of seconds and holding a fraction of the
 * memory.
 *
 * A native binary is the end of the startup story the AOT cache begins. The
 * cache replays class loading; native image removes it — the closed-world
 * compiler resolves every class, bean definition and reflective lookup ahead
 * of time and emits a self-contained executable with no JVM to boot.
 *
 * The image is built with Cloud Native Buildpacks through Spring Boot's own
 * `bootBuildImage`, so **no local GraalVM is needed**: the buildpack supplies
 * the toolchain inside the build container. A Docker daemon is the only
 * requirement. Applying the GraalVM plugin is what switches `bootBuildImage`
 * from a JVM image to a native one, and this plugin does that.
 *
 * ```
 * ./gradlew nativeImage          # build the container
 * ./gradlew nativeCompile        # a local binary instead (needs a GraalVM JDK)
 * ```
 *
 * Override the defaults when they do not fit:
 *
 * ```kotlin
 * nativeImageConfig {
 *     imageName = "registry.example.com/app"
 *     tag = "1.4.0"
 * }
 * ```
 *
 * The compiler's memory ceiling is shared with the local `nativeCompile` path
 * and set once, on the plugin that owns it:
 *
 * ```kotlin
 * graalvmNativeConfig {
 *     maxMemory = "12g"
 * }
 * ```
 *
 * Two things behave differently under a closed world and are worth knowing
 * before the first build:
 *
 * - **Conditions are evaluated once, at build time.** `@ConditionalOnProperty`,
 *   `@Profile` and `.enabled` flags freeze into the image, so a bean whose
 *   property is absent while building is not merely disabled — it is never
 *   created, and no runtime value brings it back. Anything selected by a
 *   property has to have that property set at build time.
 * - **Reflection has to be reachable.** The framework's generated code is
 *   static and needs no hints, but a type reached only reflectively does. The
 *   GraalVM reachability metadata repository is enabled here, which covers the
 *   common libraries; a project's own reflective types need
 *   `RuntimeHintsRegistrar`.
 */
plugins {
    java
    id("org.springframework.boot")
    id("dev.daymor.ultimanexus.jvm.gradle.feature.graalvm-native")
}

abstract class NativeImageConfigExtension {
    /** The image name, without a tag. Defaults to the project name. */
    abstract val imageName: Property<String>

    /** The image tag. Defaults to the project version. */
    abstract val tag: Property<String>

    /** Extra environment entries for the buildpack. */
    abstract val buildpackEnvironment: MapProperty<String, String>
}

val config = extensions.create<NativeImageConfigExtension>("nativeImageConfig")
config.imageName.convention(project.name)
config.tag.convention(project.version.toString())

graalvmNativeConfig {
    metadataRepository.set(true)
}

val nativeImageArguments = graalvmNativeConfig.maxMemory
    .zip(graalvmNativeConfig.buildParallelism) { memory, parallelism -> "-J-Xmx$memory --parallelism=$parallelism" }
    .zip(config.buildpackEnvironment) { defaults, extra ->
        listOfNotNull(defaults, extra[NATIVE_IMAGE_ARGUMENTS_ENV]).joinToString(" ")
    }

tasks.named<BootBuildImage>("bootBuildImage") {
    imageName.set(config.imageName.zip(config.tag) { name, version -> "$name:$version" })
    environment.putAll(config.buildpackEnvironment)
    environment.put(NATIVE_IMAGE_ARGUMENTS_ENV, nativeImageArguments)
}

tasks.register("nativeImage") {
    group = "build"
    description = "Builds a GraalVM native-image container of the application."

    dependsOn(tasks.named("bootBuildImage"))
}
