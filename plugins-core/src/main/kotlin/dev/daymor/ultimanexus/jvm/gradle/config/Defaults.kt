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

object Defaults {
    const val JDK_VERSION = 25
    const val PLATFORM_PATH = ":versions"
    const val AGGREGATION_PATH = ":"
    const val SPOTBUGS_EFFORT = "MAX"
    const val SPOTBUGS_REPORT_LEVEL = "LOW"
    val SPOTBUGS_DEFAULT_SOURCE_SETS = listOf("main")
    val DEPENDENCY_ANALYSIS_DEFAULT_SOURCE_SETS = listOf("main", "test")
    const val TEST_MAX_HEAP_SIZE = "1g"
    const val CONTEXT_TEST_MAX_HEAP_SIZE = "3g"
    const val TEST_FORK_EVERY = 0L

    /**
     * How many context-booting test classes share one JVM before it is replaced.
     *
     * A suite that boots an application context per class keeps every one of them reachable for as
     * long as its JVM lives, so a long suite grows until it thrashes rather than fails — the worst
     * outcome, because a thrashing JVM is indistinguishable from a slow one. Recycling the JVM
     * bounds that growth; the cost is one context start per batch, paid only by the suites that
     * boot contexts at all.
     *
     * 64 since 2026-10-22: recycling every 8 classes made a 47-class functional suite 40 % slower
     * than never recycling, while 64 matched it (see the measurements in test-plugins.adoc). A
     * consumer with heap pressure sets a lower `test.suite.<name>.forkEvery`.
     */
    const val CONTEXT_TEST_FORK_EVERY = 64L
    const val FILE_ENCODING = "UTF-8"
    const val JUNIT_TIMEOUT_SYSTEM_PROPERTY = "junit.jupiter.execution.timeout.default"
    const val CONTAINER_REUSE_SYSTEM_PROPERTY = "test.container.reuse"
    val DEFAULT_TEST_SUITES = listOf("integrationTest", "functionalTest", "performanceTest")
    val CONTEXT_BOOTING_SUITES = listOf("integrationTest", "functionalTest")
    val SUITES_WITHOUT_BYTEBUDDY = listOf("performanceTest")
    val SUITES_WITHOUT_JACOCO = listOf("performanceTest")
    const val PROJECT_STRUCTURE_DEPTH = 1
    val PROJECT_STRUCTURE_EXCLUSIONS = listOf("gradle/plugins", "*-gradle-plugins", "build")
    const val SHARED_GRADLE_PATH = "../gradle/"
    const val SHARED_PROPERTIES_FILE = "shared.properties"
    const val VERSION_CATALOG_NAME = "libs"
    const val BUILD_GRADLE_KTS = "build.gradle.kts"
    const val SETTINGS_GRADLE_KTS = "settings.gradle.kts"
    const val GRADLE_KTS_EXTENSION = ".gradle.kts"

    object Antora {
        val STATIC_FILE_PATTERNS = listOf("*.html", "*.png", "*.ico", "*.svg", "*.jpg", "*.webp")
    }

    object Benchmark {
        const val DEFAULT_THRESHOLD_PERCENT = 20.0
        const val BASELINE_DIRECTORY = "perf-baselines"
        const val RESULT_DIRECTORY = "reports/jmh"
    }

    object DependencyScope {
        const val IMPLEMENTATION = "implementation"
        const val API = "api"
        const val COMPILE_ONLY = "compileOnly"
        const val COMPILE_ONLY_API = "compileOnlyApi"
        const val RUNTIME_ONLY = "runtimeOnly"
        const val ANNOTATION_PROCESSOR = "annotationProcessor"
        const val TEST_IMPLEMENTATION = "testImplementation"
    }

    object TaskGroup {
        const val BUILD = "build"
        const val VERIFICATION = "verification"
        const val VERIFICATION_OTHER = "verification.other"
        const val DOCUMENTATION = "documentation"
        const val PUBLISHING = "publishing"
        const val PUBLISHING_OTHER = "publishing.other"
    }

    object ConfigurationName {
        const val BYTE_BUDDY_AGENT = "byteBuddyAgent"
        const val CHECKSTYLE_CHECK_ARTIFACT = "checkstyleCheckArtifact"
        const val PMD_CHECK_ARTIFACT = "pmdCheckArtifact"
        const val SPOTBUGS_CHECK_ARTIFACT = "spotbugsCheckArtifact"
        const val FORMAT_CHECK_ARTIFACT = "formatCheckArtifact"
    }

    object UltimaNexusJvm {

        object Archetype {
            const val CLASSIC_BACKEND = "classic-backend"
            const val CLASSIC_FULLSTACK = "classic-fullstack"
            const val PERFORMANCE_BACKEND = "performance-backend"
            const val PERFORMANCE_FULLSTACK = "performance-fullstack"
            const val REACTIVE_BACKEND = "reactive-backend"
            const val REACTIVE_FULLSTACK = "reactive-fullstack"
            const val BASE = "base"
            const val ENTITY_ONLY = "entity-only"

            val SUPPORTED = listOf(
                CLASSIC_BACKEND, CLASSIC_FULLSTACK,
                PERFORMANCE_BACKEND, PERFORMANCE_FULLSTACK,
                REACTIVE_BACKEND, REACTIVE_FULLSTACK,
                BASE, ENTITY_ONLY
            )

            val REACTIVE = setOf(REACTIVE_BACKEND, REACTIVE_FULLSTACK)

            val PERFORMANCE = setOf(PERFORMANCE_BACKEND, PERFORMANCE_FULLSTACK)

            /**
             * The archetypes that ship a user interface. A `-backend` archetype
             * publishes an API and nothing else, so applying a frontend plugin to
             * one leaves its build looking for a UI toolchain the application does
             * not have.
             */
            val FULLSTACK = setOf(CLASSIC_FULLSTACK, PERFORMANCE_FULLSTACK, REACTIVE_FULLSTACK)
        }

        const val DEFAULT_ARCHETYPE = Archetype.CLASSIC_BACKEND
        const val DEFAULT_USE_HIBERNATE = true

        /**
         * The processor option naming where the Kotlin Multiplatform client
         * sources are written.
         *
         * They target another toolchain, so unlike every other generated
         * artefact they cannot travel through the annotation processor's filer
         * and have to be written to a source root directly.
         */
        const val KMP_OUTPUT_PROCESSOR_OPTION = "ultimanexus.kmp.output"

        /**
         * Where an application writes its generated multiplatform client,
         * relative to its own build directory. Generated, never committed:
         * the multiplatform module compiles it from here as a `commonMain`
         * source directory.
         */
        const val KMP_GENERATED_SOURCES_PATH = "generated/ultimanexus/kmp/commonMain/kotlin"

        /**
         * The `Usage` attribute value marking the generated multiplatform
         * client sources, so a project dependency on the application resolves
         * exactly that directory rather than its jar.
         */
        const val KMP_SOURCES_USAGE = "ultimanexus-kmp-sources"

        /**
         * The processor option naming where the files a user owns are scaffolded once: the
         * multiplatform module's own source set, since a scaffold lives on as the user's code.
         */
        const val KMP_SCAFFOLD_PROCESSOR_OPTION = "ultimanexus.kmp.scaffold"

        /** The source set a scaffold is written into, relative to the multiplatform module. */
        const val KMP_SCAFFOLD_SOURCE_SET_PATH = "src/commonMain/kotlin"

        /** The consumable configuration an application exposes its generated client on. */
        const val KMP_SOURCES_ELEMENTS = "ultimaNexusKmpSourcesElements"

        /** The configuration a multiplatform module declares the application it compiles the client of. */
        const val KMP_SOURCES = "ultimaNexusKmpSources"

        /** The configuration that resolves the application's generated client to a source directory. */
        const val KMP_SOURCES_PATH = "ultimaNexusKmpSourcesPath"

        /**
         * The processor option selecting the schema-only pass, which emits
         * the migration but withholds the adapters written against a code
         * generator's output.
         */
        const val SCHEMA_PHASE_PROCESSOR_OPTION = "ultimanexus.persist.phase=migrations"

        /**
         * The processor option naming the persistence backend an entity gets when it
         * carries no `@Persist*` annotation of its own. Which backend is right is a
         * property of the assembled stack rather than of the entity, and only the
         * build knows which stack it assembled.
         */
        const val DEFAULT_PERSISTENCE_PROCESSOR_OPTION = "ultimanexus.persist.default"

        /**
         * The processor option naming the package the jOOQ code generator emits its
         * `Tables` class into. The generated jOOQ adapter is written against that
         * class, so the generator and the processor must agree on one package.
         */
        const val JOOQ_TABLES_PACKAGE_PROCESSOR_OPTION = "ultimanexus.jooq.tables.package"

        /**
         * Returns the persistence backend the given archetype provides at runtime, or
         * `null` for an archetype that assembles no store — a value the option should
         * then not be set to at all, leaving the processor on its own default.
         */
        fun defaultPersistenceFor(archetype: String): String? = when (archetype) {
            Archetype.PERFORMANCE_BACKEND, Archetype.PERFORMANCE_FULLSTACK -> "r2dbc"
            Archetype.REACTIVE_BACKEND, Archetype.REACTIVE_FULLSTACK -> "r2dbc"
            Archetype.CLASSIC_BACKEND, Archetype.CLASSIC_FULLSTACK -> "jpa"
            else -> null
        }

        /**
         * Returns the persistence backend the build should assemble: the one named
         * explicitly, or the archetype's own default when none is.
         *
         * An archetype states which stack to assemble, and its persistence default
         * follows from that stack. An application that wants a different store —
         * type-safe SQL under an otherwise reactive shape, say — names it here rather
         * than giving up the rest of the archetype.
         */
        fun persistenceFor(archetype: String, override: String?): String? =
            override?.takeIf { it.isNotBlank() } ?: defaultPersistenceFor(archetype)

        object CatalogLibrary {
            const val STARTER = "ultima-nexus-jvm-starter"
            const val ANNOTATION = "ultima-nexus-jvm-annotation"
            const val PROCESSOR = "ultima-nexus-jvm-processor"
            const val TEST_PROCESSOR = "ultima-nexus-jvm-test-processor"
            const val STARTER_TEST_BASE = "ultima-nexus-jvm-starter-test-base"
            const val STARTER_INTEGRATION_TEST = "ultima-nexus-jvm-starter-integration-test"
            const val STARTER_FUNCTIONAL_TEST = "ultima-nexus-jvm-starter-functional-test"
            const val STARTER_PERFORMANCE_TEST = "ultima-nexus-jvm-starter-performance-test"
            const val JMH_GENERATOR_ANNPROCESS = "jmh-generator-annprocess"
            const val CONTRACT_UI = "ultima-nexus-jvm-application-contract-ui"
            const val CONFIGURATION_FRONTEND = "ultima-nexus-jvm-configuration-spring-frontend"
            const val FRONTEND_VAADIN = "ultima-nexus-jvm-frontend-vaadin"
            const val FRONTEND_HTMX = "ultima-nexus-jvm-frontend-htmx"
            const val KMP_CLIENT = "ultima-nexus-jvm-kmp-client"
            const val KMP_FRONTEND = "ultima-nexus-jvm-kmp-frontend"
            const val KMP_STORE = "ultima-nexus-jvm-kmp-store"
            const val KMP_STORE_SQLDELIGHT = "ultima-nexus-jvm-kmp-store-sqldelight"
            const val KMP_SHELL = "ultima-nexus-jvm-kmp-shell"
            const val KTOR_CLIENT_OKHTTP = "ktor-client-okhttp"
            const val KTOR_CLIENT_DARWIN = "ktor-client-darwin"
            const val KTOR_CLIENT_JS = "ktor-client-js"
            const val KTOR_CLIENT_CONTENT_NEGOTIATION = "ktor-client-content-negotiation"
            const val KTOR_SERIALIZATION_KOTLINX_JSON = "ktor-serialization-kotlinx-json"
            const val KOTLINX_BROWSER = "kotlinx-browser"
            const val ANDROIDX_ACTIVITY_COMPOSE = "androidx-activity-compose"
            const val BATIK_TRANSCODER = "batik-transcoder"
            const val THYMELEAF = "thymeleaf"
            const val HTMX_WEBJAR = "htmx-webjar"
            const val HTMX_SPRING_BOOT = "htmx-spring-boot"
            const val SPRING_BOOT_STARTER_THYMELEAF = "spring-boot-starter-thymeleaf"
            const val VAADIN_SPRING_BOOT_STARTER = "vaadin-spring-boot-starter"
        }
    }

    object Frontend {
        const val DEFAULT_VAADIN_PRODUCTION_MODE = true
    }

    object Multiplatform {
        /**
         * The targets a multiplatform module builds for when the consumer names none.
         *
         * Covers the platforms a shared module is normally written for: the two mobile ones, the
         * JVM and the browser. `linuxX64` is deliberately absent — Compose Multiplatform publishes
         * nothing for it, so including it would make the default a set that no module carrying UI
         * can satisfy, failing with an error that names a Compose dependency rather than the
         * target that caused it. A module that ships somewhere else names its own list: the
         * headless store backends add `linuxX64`, and the SQLDelight one drops `wasmJs`, which its
         * drivers do not cover.
         *
         * Android needs an SDK and the iOS targets need Xcode, so a checkout missing either fails
         * when it reaches that target. That is deliberate: a default that quietly dropped a
         * platform would publish an artefact missing one a consumer asked for. Point a build with
         * no SDK at a narrower list rather than relying on the default.
         */
        const val DEFAULT_TARGETS = "jvm,android,iosArm64,iosSimulatorArm64,wasmJs"

        const val DEFAULT_JVM_TOOLCHAIN = 25

        /**
         * The Android API the shared code is compiled against, and the oldest it runs on.
         *
         * 37 is the current stable platform, and the level Compose Multiplatform compiles against
         * from 1.12. 24 covers effectively every device still receiving applications while
         * staying below the level where the desugaring requirements change.
         */
        const val DEFAULT_ANDROID_COMPILE_SDK = 37

        const val DEFAULT_ANDROID_MIN_SDK = 24

        /**
         * Library modules declare their API visibility explicitly by default: a published
         * multiplatform artefact that leaks an unintended public declaration cannot take it back
         * without breaking consumers.
         */
        const val DEFAULT_EXPLICIT_API = true
    }

    /** Defaults for an installable Android application module. */
    object AndroidApp {

        /** Matches the shared multiplatform target so one build has one platform level. */
        const val DEFAULT_COMPILE_SDK = 37

        const val DEFAULT_MIN_SDK = 24

        /**
         * Targeting the compiled platform is what Play requires and what opts the application into
         * current behaviour; a lower value silently keeps legacy semantics.
         */
        const val DEFAULT_TARGET_SDK = 37

        const val DEFAULT_VERSION_CODE = 1

        const val DEFAULT_VERSION_NAME = "0.1.0"

        /**
         * Android's toolchain must not be GraalVM: its `java.base` injects a mandatory
         * `jdk.internal.vm.ci` dependency that Android's replacement `java.base` cannot satisfy, so
         * jlink fails on any GraalVM JDK. Naming a vendor rather than only a version is what avoids
         * it when GraalVM is the machine's default JDK.
         */
        const val DEFAULT_TOOLCHAIN_VENDOR = "ADOPTIUM"

        const val DEFAULT_JVM_TOOLCHAIN = 25

        /**
         * Off by default: `BuildConfig` is generated code in the application's own namespace, and an
         * application that never reads it should not have it appear.
         */
        const val DEFAULT_BUILD_CONFIG = false

        /**
         * On: the shell's scaffolded `MainActivity` extends `ComponentActivity` and calls `setContent`, and so does
         * nearly every Compose application. Off for one that supplies its own activity base.
         */
        const val DEFAULT_ACTIVITY_COMPOSE = true
    }

    object DesktopApp {

        /**
         * Installers are versioned independently of the project: `msi` caps each part at 255 and
         * `dmg` rejects anything that is not plain digits, so a Gradle version like `1.0-SNAPSHOT`
         * fails the packaging step rather than the build that produced it.
         */
        const val DEFAULT_PACKAGE_VERSION = "1.0.0"

        /**
         * Only the current operating system's format is built, because jpackage cannot
         * cross-compile: asking for a `dmg` on Linux fails the task rather than skipping it.
         */
        const val DEFAULT_TARGET_FORMATS = "currentOs"

        /**
         * Off by default: jlink bundles only the modules the application needs, and including all of
         * them roughly doubles the installer for a dependency nothing loads. Turn it on when a
         * runtime `ClassNotFoundException` names a JDK module, or list that module instead.
         */
        const val DEFAULT_INCLUDE_ALL_MODULES = false

        /** jpackage requires 17 or later; the framework's own baseline is higher. */
        const val DEFAULT_JVM_TOOLCHAIN = 25
    }

    object WebApp {

        /**
         * The bundle the generated page loads. Named after the module rather than fixed, so two web
         * applications served from one host do not overwrite each other's script.
         */
        const val DEFAULT_OUTPUT_FILE_NAME_SUFFIX = ".js"

        /**
         * WebAssembly rather than JavaScript: it is the target Compose Multiplatform's web support
         * is built on, and the one whose canvas renderer matches the other platforms.
         */
        const val DEFAULT_TARGET = "wasmJs"

        /**
         * A fixed port away from the toolchain's own default of 8080.
         *
         * 8080 is where a Spring Boot backend listens — and where the default development proxy
         * forwards: whichever of the two starts first takes the port, so the backend either fails to bind
         * or the browser opens the backend instead of the bundle. A fixed, different port keeps both
         * predictable. An application whose backend listens elsewhere sets the proxy target and, if it
         * clashes, this port.
         */
        const val DEFAULT_DEV_SERVER_PORT = 8081

        /**
         * Request path the development server forwards to the backend.
         *
         * A browser bundle is bound to its page origin, so a client calling a relative API path
         * reaches the development server itself and every request answers 404 — while the same
         * relative path is correct in production, where one origin serves both the bundle and the
         * API. Forwarding restores that single origin during development instead of making the
         * client call an absolute URL, which would turn every development request cross-origin and
         * demand CORS on a code path production never takes.
         *
         * Ends in a slash because the development server matches it as a plain prefix: a bare `/api` also forwards
         * any page of the application's own whose name starts with it, such as `/api-docs.html`.
         */
        const val DEFAULT_DEV_PROXY_CONTEXT = "/api/"

        /** Where a Spring Boot application listens unless it is told otherwise. */
        const val DEFAULT_DEV_PROXY_TARGET = "http://localhost:8080"

        /**
         * The routes a provider sign-in uses outside the API prefix: the framework's broker and Spring Security's own
         * paths, which the provider's registered redirect URI names. Forwarded together with the API when the sign-in
         * callback page is served, so the popup's whole round trip stays on one origin. Each ends in a slash for the
         * same prefix-match reason as [DEFAULT_DEV_PROXY_CONTEXT].
         */
        val SIGN_IN_PROXY_CONTEXTS: List<String> = listOf("/oauth2/", "/login/oauth2/")

        /**
         * The channel the framework's popup authorisation browser listens on. The callback page posts its own address
         * there, because `window.opener` is gone once the popup has visited a provider that sends
         * `Cross-Origin-Opener-Policy`.
         */
        const val DEFAULT_OAUTH_CALLBACK_CHANNEL = "federated-sign-in"

        /** The page the provider's registered redirect URI names, served beside the bundle. */
        const val OAUTH_CALLBACK_FILE = "oauth2-callback.html"
    }

    object GraalvmNative {

        /**
         * Memory ceiling for the native-image compiler.
         *
         * Enough for a Spring Boot application's closed-world analysis; below
         * this the build is killed part-way through with only an exit code to
         * show for twenty minutes of work.
         */
        const val MAX_MEMORY = "5g"

        /**
         * Threads the native-image compiler may use.
         *
         * Thread count and memory multiply, and the compiler's own default is
         * every available processor — so on a machine with more cores than
         * gigabytes, an unbounded thread count is what turns [MAX_MEMORY] into
         * an out-of-memory kill instead of a faster build. Four keeps the
         * build parallel while leaving the ceiling meaningful.
         */
        const val BUILD_PARALLELISM = 4
    }

    object Repositories {
        const val INCLUDE_MAVEN_CENTRAL = true
        const val INCLUDE_MAVEN_LOCAL = false
        const val ALLOW_INSECURE_PROTOCOL = false

        /**
         * The groups Google's Maven repository is the only publisher of.
         *
         * Google's repository is added narrowed to these rather than opened
         * wholesale, so that a typo in any other coordinate fails loudly
         * instead of silently resolving something unexpected from it.
         */
        val GOOGLE_GROUP_PATTERNS = listOf(
            "com\\.android.*",
            "androidx\\..*",
            "com\\.google\\.testing\\.platform",
        )

        /**
         * The plugins whose dependencies Google's Maven repository is the only
         * publisher of, and which therefore turn it on by default.
         *
         * The Android application plugin is listed as well as the multiplatform
         * one because an installable Android application is NOT a multiplatform
         * module: from AGP 9 the multiplatform plugin is no longer compatible
         * with `com.android.application`, so an APK is built by a separate
         * application module depending on the shared one. Keying only on
         * multiplatform switched Google's repository off for exactly the module
         * that needs it, and the build failed resolving `aapt2` — an artifact
         * published nowhere else.
         */
        val GOOGLE_REPOSITORY_PLUGINS = listOf(
            "org.jetbrains.kotlin.multiplatform",
            "com.android.application",
        )
    }
}
