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

package dev.daymor.ultimanexus.jvm.gradle.config

object PropertyKeys {
    object Identity {
        const val ROOT_PROJECT_NAME = "rootProjectName"
        const val VERSION = "version"
        const val GROUP_ID = "groupId"
        const val DESCRIPTION = "description"
    }

    object Plugin {
        const val WEBSITE = "pluginWebsite"
        const val VCS_URL = "pluginVcsUrl"
        const val TAGS = "pluginTags"
        const val ID_PREFIX = "pluginIdPrefix"
    }

    object Build {
        const val INCLUDED_BUILDS = "includedBuilds"
        const val COMPOSITE_BUILD_PREFIX = "compositeBuildPrefix"
        const val SHARED_GRADLE_PATH = "sharedGradlePath"
        const val PROJECT_STRUCTURE_DEPTH = "projectStructureDepth"
        const val PROJECT_STRUCTURE_EXCLUSIONS = "projectStructureExclusions"
    }

    const val JDK_VERSION = "jdkVersion"

    /** Opt-in Error Prone with NullAway (`feature.error-prone`); everything is off unless `enabled` is true. */
    object ErrorProne {
        const val ENABLED = "errorprone.enabled"
        const val VERSION = "errorprone.version"
        const val BUILTIN_WARNINGS = "errorprone.builtinWarnings"
        const val TEST_CODE = "errorprone.testCode"
        const val EXCLUDED_PATHS = "errorprone.excludedPaths"
        const val NULLAWAY_VERSION = "errorprone.nullaway.version"
        const val NULLAWAY_SEVERITY = "errorprone.nullaway.severity"
        const val NULLAWAY_ANNOTATED_PACKAGES = "errorprone.nullaway.annotatedPackages"
        const val NULLAWAY_ONLY_NULL_MARKED = "errorprone.nullaway.onlyNullMarked"
        const val NULLAWAY_JSPECIFY_MODE = "errorprone.nullaway.jspecifyMode"
    }

    object Test {
        const val MAX_HEAP_SIZE = "test.maxHeapSize"
        const val MAX_PARALLEL_FORKS = "test.maxParallelForks"
        const val FORK_EVERY = "test.forkEvery"
        const val SHOW_STANDARD_STREAMS = "test.showStandardStreams"
        const val FILE_ENCODING = "test.fileEncoding"
        const val USE_BYTE_BUDDY_AGENT = "test.useByteBuddyAgent"
        const val USE_JACOCO = "test.useJacoco"
        const val SUITES = "test.suites"
        const val SUITE_PREFIX = "test.suite."
        const val CONTAINER_REUSE = "test.containerReuse"
        const val CONTEXT_BOOTING_CONCURRENCY = "test.contextBootingConcurrency"
        const val TIMEOUT_JUNIT = "test.timeout.junit"
        const val TIMEOUT_GRADLE = "test.timeout.gradle"
        const val SUITE_TIMEOUT_JUNIT = "timeout.junit"
        const val SUITE_TIMEOUT_GRADLE = "timeout.gradle"
    }

    object Checkstyle {
        const val CONFIG_FILE = "checkstyle.configFile"
        const val HEADER_FILE = "checkstyle.headerFile"
        const val SUPPRESSIONS_FILE = "checkstyle.suppressionsFile"
        const val FILE_SUPPRESSIONS_FILE = "checkstyle.fileSuppressionsFile"
    }

    object Pmd {
        const val RULE_SET_FILE = "pmd.ruleSetFile"
        const val TEST_RULE_SET_FILE = "pmd.testRuleSetFile"
        const val USE_TEST_RULESET_FOR_MAIN = "pmd.useTestRulesetForMain"
    }

    object SpotBugs {
        const val IGNORE_FAILURES = "spotbugs.ignoreFailures"
        const val SHOW_STACK_TRACES = "spotbugs.showStackTraces"
        const val SHOW_PROGRESS = "spotbugs.showProgress"
        const val EFFORT = "spotbugs.effort"
        const val REPORT_LEVEL = "spotbugs.reportLevel"
        const val EXCLUDE_FILTER_FILE = "spotbugs.excludeFilterFile"
        const val USE_AUX_CLASSPATH = "spotbugs.useAuxClasspath"
        const val ADDITIONAL_SOURCE_SETS = "spotbugs.additionalSourceSets"
    }

    object DependencyAnalysis {
        const val INCLUDE_SOURCE_SETS = "dependencyAnalysis.includeSourceSets"
    }

    object QualityCheck {
        const val ALLOW_GENERIC_DEFAULTS = "check.allowGenericDefaults"
    }

    object Format {
        const val GRADLE_KOTLIN_TARGET = "formatGradleRoot.kotlinGradleTarget"
        const val GRADLE_KOTLIN_VERSION = "formatGradleRoot.kotlinTarget"
        const val JAVA_FORMATTER_CONFIG = "formatJava.formatterConfigFile"
        const val JAVA_LICENSE_HEADER_FILE = "formatJava.licenseHeaderFile"
        const val JAVA_LICENSE_HEADER_TEXT = "formatJava.licenseHeaderText"
        const val KOTLIN_LICENSE_HEADER = "formatKotlin.licenseHeader"
        const val KOTLIN_LICENSE_HEADER_FILE = "formatKotlin.licenseHeaderFile"
        const val KOTLIN_LICENSE_HEADER_TEXT = "formatKotlin.licenseHeaderText"
        const val IMPORT_SAME_PACKAGE_DEPTH = "formatJava.importSamePackageDepth"
        const val IMPORT_STANDARD_PACKAGE_REGEX = "formatJava.importStandardPackageRegex"
        const val IMPORT_SPECIAL_IMPORTS_REGEX = "formatJava.importSpecialImportsRegex"
        const val COMPANY = "company"
    }

    object Publish {
        const val PROJECT_URL = "publish.projectUrl"
        const val INCEPTION_YEAR = "publish.inceptionYear"
        const val LICENSE_NAME = "publish.licenseName"
        const val LICENSE_URL = "publish.licenseUrl"
        const val DEVELOPER_ID = "publish.developerId"
        const val DEVELOPER_NAME = "publish.developerName"
        const val DEVELOPER_EMAIL = "publish.developerEmail"
        const val DEVELOPER_URL = "publish.developerUrl"
        const val DEVELOPER_ORGANIZATION = "publish.developerOrganization"
        const val DEVELOPER_ORGANIZATION_URL = "publish.developerOrganizationUrl"
        const val SCM_URL = "publish.scmUrl"
        const val SCM_CONNECTION = "publish.scmConnection"
        const val SCM_DEVELOPER_CONNECTION = "publish.scmDeveloperConnection"
        const val ISSUES_URL = "publish.issuesUrl"
        const val CENTRAL_STAGING_DIR = "centralStagingDir"
        const val PUBLISHING_TYPE = "mavenCentralPublishingType"
        const val SIGNING_KEY = "signingKey"
        const val SIGNING_PASSWORD = "signingPassword"
        const val MAVEN_CENTRAL_USERNAME = "mavenCentralUsername"
        const val MAVEN_CENTRAL_PASSWORD = "mavenCentralPassword"
        const val MODULES = "publishModules"
        const val CENTRAL_BUNDLE_MAX_MEGABYTES = "centralBundleMaxMegabytes"
    }

    object DependencyRules {
        const val PLATFORM_PATH = "dependencyRules.platformPath"
        const val AGGREGATION_PATH = "dependencyRules.aggregationPath"
        const val AUTO_CONSUME_PLATFORM = "dependencyRules.autoConsumePlatform"
    }

    object CodeCoverage {
        const val EXCLUDE_PATTERNS = "codeCoverage.excludePatterns"
    }

    object VersionPlatform {
        const val INCLUDE_SPRING_BOOT_BOM = "versionPlatform.includeSpringBootBom"
        const val SPRING_BOOT_BOM_LIBRARY = "versionPlatform.springBootBomLibrary"
    }

    object UltimaNexusJvm {
        const val ARCHETYPE = "ultimaNexusJvm.archetype"
        const val PERSISTENCE = "ultimaNexusJvm.persistence"
        const val USE_HIBERNATE = "ultimaNexusJvm.useHibernate"
    }

    object Frontend {
        const val VAADIN_PRODUCTION_MODE = "ultimaNexusJvm.frontend.vaadinProductionMode"
    }

    object Toolchain {
        const val AUTO_PROVISION = "ultimaNexusJvm.toolchain.autoProvision"
    }

    object Multiplatform {
        const val TARGETS = "ultimaNexusJvm.multiplatform.targets"
        const val CLIENT_PROJECT = "ultimaNexusJvm.multiplatform.clientProject"
        const val SERVER_PROJECT = "ultimaNexusJvm.multiplatform.serverProject"
        const val JVM_TOOLCHAIN = "ultimaNexusJvm.multiplatform.jvmToolchain"
        const val EXPLICIT_API = "ultimaNexusJvm.multiplatform.explicitApi"
        const val ANDROID_NAMESPACE = "ultimaNexusJvm.multiplatform.android.namespace"
        const val ANDROID_COMPILE_SDK = "ultimaNexusJvm.multiplatform.android.compileSdk"
        const val ANDROID_MIN_SDK = "ultimaNexusJvm.multiplatform.android.minSdk"
        const val DURABLE_STORE = "ultimaNexusJvm.multiplatform.durableStore"
        const val CLIENT_STACK = "ultimaNexusJvm.multiplatform.clientStack"
        const val CLIENT_STACK_SKIP = "ultimaNexusJvm.multiplatform.clientStack.skip"
    }

    object AndroidApp {
        const val APPLICATION_ID = "ultimaNexusJvm.android.applicationId"
        const val NAMESPACE = "ultimaNexusJvm.android.namespace"
        const val COMPILE_SDK = "ultimaNexusJvm.android.compileSdk"
        const val MIN_SDK = "ultimaNexusJvm.android.minSdk"
        const val TARGET_SDK = "ultimaNexusJvm.android.targetSdk"
        const val VERSION_CODE = "ultimaNexusJvm.android.versionCode"
        const val VERSION_NAME = "ultimaNexusJvm.android.versionName"
        const val LABEL = "ultimaNexusJvm.android.label"
        const val JVM_TOOLCHAIN = "ultimaNexusJvm.android.jvmToolchain"
        const val TOOLCHAIN_VENDOR = "ultimaNexusJvm.android.jvmVendor"
        const val BUILD_CONFIG = "ultimaNexusJvm.android.buildConfig"
        const val APPLICATION_CLASS = "ultimaNexusJvm.android.applicationClass"
        const val SHELL = "ultimaNexusJvm.android.shell"
        const val SHELL_AUTH = "ultimaNexusJvm.android.shell.auth"
        const val REDIRECT_URI = "ultimaNexusJvm.android.redirectUri"
        const val REDIRECT_ACTIVITY = "ultimaNexusJvm.android.redirectActivity"
        const val CLEARTEXT_HOSTS = "ultimaNexusJvm.android.cleartextHosts"
        const val BASE_URL = "ultimaNexusJvm.android.baseUrl"
        const val ACTIVITY_COMPOSE = "ultimaNexusJvm.android.activityCompose"
        const val THEME = "ultimaNexusJvm.android.theme"
        const val WINDOW_BACKGROUND = "ultimaNexusJvm.android.windowBackground"
        const val LAUNCHER_ICON = "ultimaNexusJvm.android.launcherIcon"
        const val LAUNCHER_ICON_ROUND = "ultimaNexusJvm.android.launcherIconRound"
    }

    object DesktopApp {
        const val MAIN_CLASS = "ultimaNexusJvm.desktop.mainClass"
        const val PACKAGE_NAME = "ultimaNexusJvm.desktop.packageName"
        const val PACKAGE_VERSION = "ultimaNexusJvm.desktop.packageVersion"
        const val DESCRIPTION = "ultimaNexusJvm.desktop.description"
        const val VENDOR = "ultimaNexusJvm.desktop.vendor"
        const val COPYRIGHT = "ultimaNexusJvm.desktop.copyright"
        const val TARGET_FORMATS = "ultimaNexusJvm.desktop.targetFormats"
        const val MODULES = "ultimaNexusJvm.desktop.modules"
        const val INCLUDE_ALL_MODULES = "ultimaNexusJvm.desktop.includeAllModules"
        const val JVM_TOOLCHAIN = "ultimaNexusJvm.desktop.jvmToolchain"
    }

    object WebApp {
        const val TITLE = "ultimaNexusJvm.web.title"
        const val OUTPUT_FILE_NAME = "ultimaNexusJvm.web.outputFileName"
        const val TARGET = "ultimaNexusJvm.web.target"
        const val DEV_SERVER_PORT = "ultimaNexusJvm.web.devServerPort"
        const val DEV_PROXY_CONTEXT = "ultimaNexusJvm.web.devProxyContext"
        const val DEV_PROXY_TARGET = "ultimaNexusJvm.web.devProxyTarget"
        const val FONTS = "ultimaNexusJvm.web.fonts"
        const val ICON = "ultimaNexusJvm.web.icon"
        const val MANIFEST = "ultimaNexusJvm.web.manifest"
        const val APPLE_TOUCH_ICON = "ultimaNexusJvm.web.appleTouchIcon"
        const val THEME_COLOR = "ultimaNexusJvm.web.themeColor"
        const val OAUTH_CALLBACK = "ultimaNexusJvm.web.oauthCallback"
        const val OAUTH_CALLBACK_CHANNEL = "ultimaNexusJvm.web.oauthCallbackChannel"
    }

    object Icons {
        const val SOURCE = "ultimaNexusJvm.icons.source"
        const val FOREGROUND_SOURCE = "ultimaNexusJvm.icons.foregroundSource"
        const val BACKGROUND_SOURCE = "ultimaNexusJvm.icons.backgroundSource"
        const val SHORT_NAME = "ultimaNexusJvm.icons.shortName"
        const val MONOCHROME_SOURCE = "ultimaNexusJvm.icons.monochromeSource"
        const val BACKGROUND_COLOR = "ultimaNexusJvm.icons.backgroundColor"
        const val NAME = "ultimaNexusJvm.icons.name"
        const val THEME_COLOR = "ultimaNexusJvm.icons.themeColor"
    }

    object Develocity {
        const val ENABLED = "develocity.enabled"
        const val SERVER_URL = "develocity.serverUrl"
    }

    object GitHooks {
        const val PRE_COMMIT_SCRIPT = "gitHooks.preCommitScript"
        const val PRE_PUSH_SCRIPT = "gitHooks.prePushScript"
    }

    object BuildCache {
        const val LOCAL_ENABLED = "buildCache.local.enabled"
        const val REMOTE_URL = "buildCache.remote.url"
        const val REMOTE_USERNAME = "buildCache.remote.username"
        const val REMOTE_PASSWORD = "buildCache.remote.password"
        const val REMOTE_PUSH = "buildCache.remote.push"
    }

    object Repositories {
        const val INCLUDE_MAVEN_CENTRAL = "repositories.includeMavenCentral"
        const val INCLUDE_MAVEN_LOCAL = "repositories.includeMavenLocal"
        const val INCLUDE_GOOGLE = "repositories.includeGoogle"
        const val ADDITIONAL_REPOS = "repositories.additional"
        const val REPO_PREFIX = "repositories.repo."
        const val URL_SUFFIX = ".url"
        const val USERNAME_SUFFIX = ".username"
        const val PASSWORD_SUFFIX = ".password"
        const val ALLOW_INSECURE_SUFFIX = ".allowInsecureProtocol"
    }

    object Antora {
        const val STATIC_FILE_PATTERNS = "antora.staticFilePatterns"
    }

    object GraalvmNative {
        const val VERBOSE = "graalvmNative.verbose"
        const val QUICK_BUILD = "graalvmNative.quickBuild"
        const val RICH_OUTPUT = "graalvmNative.richOutput"
        const val METADATA_REPOSITORY = "graalvmNative.metadataRepository"
        const val MAX_MEMORY = "graalvmNative.maxMemory"
        const val BUILD_PARALLELISM = "graalvmNative.buildParallelism"
    }
}
