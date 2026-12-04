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

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.gradle.tasks.ProcessApplicationManifest
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidApiLevel
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidApplicationIdentity
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidApplicationManifest
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidBaseUrl
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidCompileSdk
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidNetworkSecurityConfig
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidRedirect
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidShell
import dev.daymor.ultimanexus.jvm.gradle.android.AndroidTheme
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults.UltimaNexusJvm.CatalogLibrary
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.generate.GenerateTextFilesTask
import dev.daymor.ultimanexus.jvm.gradle.icons.AppIconsWiring
import dev.daymor.ultimanexus.jvm.gradle.icons.GenerateAppIconsTask
import dev.daymor.ultimanexus.jvm.gradle.icons.HexColor
import dev.daymor.ultimanexus.jvm.gradle.icons.IconDocuments
import dev.daymor.ultimanexus.jvm.gradle.icons.IconPlatform
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.android-application
 *
 * Turns a module into an installable Android application. A shared multiplatform
 * module builds an `.aar`, which is a library: it has no manifest, no launcher
 * and no `applicationId`, so nothing it contains can be installed on a device.
 * This plugin supplies the application half, so a module that depends on the
 * shared one produces an APK.
 *
 * It is a self-contained convention plugin with no dependency on any particular
 * framework or set of modules — it wires only the Android tool, so it works on
 * any Compose or View-based application.
 *
 * What it does:
 *   - Applies `com.android.application`. From AGP 9 that plugin provides Kotlin
 *     support itself, so no separate Kotlin Android plugin is applied.
 *   - Configures the module from
 *     `ultimaNexusJvm.android.applicationId` (defaulting to the project's group),
 *     `…namespace` (defaulting to the application id), `…compileSdk` (37; "37.1" for a minor release),
 *     `…minSdk` (24), `…targetSdk` (37), `…versionCode`, `…versionName` and
 *     `…label` (defaulting to the project name).
 *   - Generates `BuildConfig` when `ultimaNexusJvm.android.buildConfig` is `true`,
 *     so an application can read values fixed at build time — the backend URL it
 *     talks to, for instance. Off by default.
 *   - Registers the **Application class** (`…applicationClass`, or `<Name>Application` of the
 *     framework shell with `…shell` and `…shell.auth`), the **redirect activity** with its
 *     scheme/host/path filter for a provider sign-in (`…redirectUri`), and exposes the redirect as
 *     the manifest placeholders `ultimaNexusRedirectScheme`, `…Host` and `…Path`.
 *   - Writes a **network security configuration** that permits cleartext to the hosts named in
 *     `…cleartextHosts` and nowhere else; the default is no exception at all.
 *   - Compiles `BuildConfig.BASE_URL` from `…baseUrl`, validated, and turns `BuildConfig` on for it.
 *   - Sets the window theme from `…theme` (a framework style, default `DeviceDefault.NoActionBar`) and, with
 *     `…windowBackground`, a generated style so the cold-start window has the application's background.
 *   - Adds `androidx.activity:activity-compose` (`…activityCompose`, on by default).
 *   - Generates launcher icons from one SVG when `ultimaNexusJvm.icons.source` is set, and points
 *     the manifest at them.
 *   - **Generates the manifest**, declaring a launcher activity, so an
 *     application that accepts the defaults writes no XML at all. A module that
 *     ships its own `src/main/AndroidManifest.xml` keeps it — the generated one
 *     is only contributed when none is present, so declaring a permission or a
 *     second activity is done by writing the file, not by overriding a property.
 *   - Pins the JVM toolchain by **vendor as well as version**
 *     (`…jvmToolchain`, `…jvmVendor`), because Android's jlink step fails on a
 *     GraalVM JDK: its `java.base` injects a mandatory `jdk.internal.vm.ci`
 *     dependency Android's replacement cannot satisfy. On a machine whose default
 *     JDK is GraalVM, a version-only toolchain selects it and the build fails
 *     with a message naming neither cause. The pin is a filter over the JDKs a
 *     machine has, so on a GraalVM-only host it can only fail differently unless
 *     something can fetch a matching JDK — apply the
 *     `feature.toolchain-resolver` settings plugin (the settings bundle already
 *     does) and the pin is satisfied by a download instead of requiring a second
 *     JDK to be installed by hand.
 *   - Configures the module's repositories, including Google's, which the
 *     androidx and Compose artifacts an Android application resolves are
 *     published only to.
 *
 * Building this module needs an Android SDK. Point `ANDROID_HOME` at one, or
 * write `sdk.dir` into `local.properties`.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.android-application")
 * }
 *
 * dependencies {
 *     implementation(projects.sharedClient)
 * }
 * ```
 */

plugins {
    id("com.android.application")
    id("dev.daymor.ultimanexus.jvm.gradle.base.repositories")
}

val identity = AndroidApplicationIdentity.resolve(
    configuredId = project.findPropertyOrNull(PropertyKeys.AndroidApp.APPLICATION_ID),
    group = project.group.toString(),
    configuredNamespace = project.findPropertyOrNull(PropertyKeys.AndroidApp.NAMESPACE),
)

val applicationLabel = project.findPropertyOrNull(PropertyKeys.AndroidApp.LABEL) ?: project.name

val activityClassName = AndroidApplicationManifest.ACTIVITY_CLASS_NAME

val cleartextHosts = AndroidNetworkSecurityConfig.parseHosts(
    project.findPropertyOrNull(PropertyKeys.AndroidApp.CLEARTEXT_HOSTS),
)

val baseUrl = project.findPropertyOrNull(PropertyKeys.AndroidApp.BASE_URL)
    ?.takeIf { it.isNotBlank() }
    ?.let { AndroidBaseUrl.validate(it, cleartextHosts) }

val redirect = project.findPropertyOrNull(PropertyKeys.AndroidApp.REDIRECT_URI)
    ?.takeIf { it.isNotBlank() }
    ?.let { AndroidRedirect.parse(it) }

val applicationClass = AndroidShell.applicationClass(
    explicit = project.findPropertyOrNull(PropertyKeys.AndroidApp.APPLICATION_CLASS),
    shellName = project.findPropertyOrNull(PropertyKeys.AndroidApp.SHELL),
    gated = project.findPropertyOrNull(PropertyKeys.AndroidApp.SHELL_AUTH).toBoolean(),
)

val redirectActivity = project.findPropertyOrNull(PropertyKeys.AndroidApp.REDIRECT_ACTIVITY)
    ?.takeIf { it.isNotBlank() }
    ?.let { AndroidShell.className(it, PropertyKeys.AndroidApp.REDIRECT_ACTIVITY) }
    ?: AndroidShell.REDIRECT_ACTIVITY

val androidIcons = AppIconsWiring.register(project, IconPlatform.ANDROID, applicationLabel)

val launcherIcon = project.findPropertyOrNull(PropertyKeys.AndroidApp.LAUNCHER_ICON)?.takeIf { it.isNotBlank() }
    ?: IconDocuments.ANDROID_ICON_REFERENCE.takeIf { androidIcons != null }

val launcherIconRound = project.findPropertyOrNull(PropertyKeys.AndroidApp.LAUNCHER_ICON_ROUND)?.takeIf { it.isNotBlank() }
    ?: IconDocuments.ANDROID_ROUND_ICON_REFERENCE.takeIf { androidIcons != null }

val themeParent = AndroidTheme.parent(project.findPropertyOrNull(PropertyKeys.AndroidApp.THEME))

val windowBackground = project.findPropertyOrNull(PropertyKeys.AndroidApp.WINDOW_BACKGROUND)
    ?.takeIf { it.isNotBlank() }
    ?.let { HexColor.parse(it, PropertyKeys.AndroidApp.WINDOW_BACKGROUND) }

val handWrittenManifest = layout.projectDirectory.file("src/main/AndroidManifest.xml").asFile.exists()

val manifestOptions = AndroidApplicationManifest.Options(
    applicationClass = applicationClass,
    redirect = redirect,
    redirectActivity = redirectActivity,
    networkSecurityConfig = cleartextHosts.isNotEmpty(),
    icon = launcherIcon,
    roundIcon = launcherIconRound,
    theme = AndroidTheme.reference(themeParent, windowBackground),
)

val generateManifest = tasks.register<GenerateTextFilesTask>("generateAndroidManifest") {
    group = Defaults.TaskGroup.BUILD
    description = "Generates the Android manifest declaring the launcher activity."

    files.put("AndroidManifest.xml", AndroidApplicationManifest.render(applicationLabel, manifestOptions))
    outputDirectory.set(layout.buildDirectory.dir("generated/android/manifest"))
}

val generateNetworkSecurityConfig = tasks.register<GenerateTextFilesTask>("generateAndroidNetworkSecurityConfig") {
    group = Defaults.TaskGroup.BUILD
    description = "Generates the network security configuration permitting cleartext to ${PropertyKeys.AndroidApp.CLEARTEXT_HOSTS} only."

    if (cleartextHosts.isNotEmpty()) {
        files.put(AndroidNetworkSecurityConfig.RESOURCE_PATH, AndroidNetworkSecurityConfig.render(cleartextHosts))
    }
    outputDirectory.set(layout.buildDirectory.dir("generated/android/network-security"))
}

val generateTheme = tasks.register<GenerateTextFilesTask>("generateAndroidTheme") {
    group = Defaults.TaskGroup.BUILD
    description = "Generates the window theme carrying ${PropertyKeys.AndroidApp.WINDOW_BACKGROUND}."

    windowBackground?.let { files.put(AndroidTheme.RESOURCE_PATH, AndroidTheme.render(themeParent, it)) }
    outputDirectory.set(layout.buildDirectory.dir("generated/android/theme"))
}

extensions.configure<ApplicationExtension> {
    namespace = identity.namespace
    compileSdk {
        AndroidCompileSdk.apply(
            this,
            project.findPropertyOrNull(PropertyKeys.AndroidApp.COMPILE_SDK)
                ?.let { AndroidApiLevel.parse(it, PropertyKeys.AndroidApp.COMPILE_SDK) }
                ?: AndroidApiLevel(Defaults.AndroidApp.DEFAULT_COMPILE_SDK),
        )
    }

    defaultConfig {
        applicationId = identity.applicationId
        minSdk = project.findPropertyOrNull(PropertyKeys.AndroidApp.MIN_SDK)?.toInt()
            ?: Defaults.AndroidApp.DEFAULT_MIN_SDK
        targetSdk = project.findPropertyOrNull(PropertyKeys.AndroidApp.TARGET_SDK)?.toInt()
            ?: Defaults.AndroidApp.DEFAULT_TARGET_SDK
        versionCode = project.findPropertyOrNull(PropertyKeys.AndroidApp.VERSION_CODE)?.toInt()
            ?: Defaults.AndroidApp.DEFAULT_VERSION_CODE
        versionName = project.findPropertyOrNull(PropertyKeys.AndroidApp.VERSION_NAME)
            ?: Defaults.AndroidApp.DEFAULT_VERSION_NAME

        redirect?.let { target ->
            manifestPlaceholders[AndroidRedirect.SCHEME_PLACEHOLDER] = target.scheme
            manifestPlaceholders[AndroidRedirect.HOST_PLACEHOLDER] = target.host.orEmpty()
            manifestPlaceholders[AndroidRedirect.PATH_PLACEHOLDER] = target.path
        }

        baseUrl?.let { buildConfigField("String", AndroidBaseUrl.FIELD_NAME, AndroidBaseUrl.literal(it)) }
    }

    buildFeatures {
        compose = true
        buildConfig = baseUrl != null ||
            (project.findPropertyOrNull(PropertyKeys.AndroidApp.BUILD_CONFIG)?.toBoolean()
                ?: Defaults.AndroidApp.DEFAULT_BUILD_CONFIG)
    }

    if (!handWrittenManifest) {
        sourceSets.getByName("main").manifest.srcFile(generateManifest.map { task ->
            task.outputDirectory.file("AndroidManifest.xml").get().asFile
        })

        tasks.withType<ProcessApplicationManifest>().configureEach { dependsOn(generateManifest) }
    }
}

extensions.configure<ApplicationAndroidComponentsExtension> {
    onVariants { variant ->

        if (cleartextHosts.isNotEmpty()) {
            variant.sources.res?.addGeneratedSourceDirectory(generateNetworkSecurityConfig, GenerateTextFilesTask::outputDirectory)
        }
        if (windowBackground != null) {
            variant.sources.res?.addGeneratedSourceDirectory(generateTheme, GenerateTextFilesTask::outputDirectory)
        }
        androidIcons?.let { icons ->
            variant.sources.res?.addGeneratedSourceDirectory(icons, GenerateAppIconsTask::outputDirectory)
        }
    }
}

if (project.findPropertyOrNull(PropertyKeys.AndroidApp.ACTIVITY_COMPOSE)?.toBoolean()
        ?: Defaults.AndroidApp.DEFAULT_ACTIVITY_COMPOSE
) {
    val libs = getLibsCatalogOrNull(project)

    dependencies.add(
        "implementation",
        libs?.let { getLibraryOrNull(it, CatalogLibrary.ANDROIDX_ACTIVITY_COMPOSE) }
            ?: Fallbacks.ANDROIDX_ACTIVITY_COMPOSE,
    )
}

java {
    toolchain {
        languageVersion.set(
            JavaLanguageVersion.of(
                project.findPropertyOrNull(PropertyKeys.AndroidApp.JVM_TOOLCHAIN)?.toInt()
                    ?: Defaults.AndroidApp.DEFAULT_JVM_TOOLCHAIN,
            ),
        )
        vendor.set(
            JvmVendorSpec.matching(
                project.findPropertyOrNull(PropertyKeys.AndroidApp.TOOLCHAIN_VENDOR)
                    ?: Defaults.AndroidApp.DEFAULT_TOOLCHAIN_VENDOR,
            ),
        )
    }
}

logger.info("Android application '{}' configured with launcher {}", identity.applicationId, activityClassName)
