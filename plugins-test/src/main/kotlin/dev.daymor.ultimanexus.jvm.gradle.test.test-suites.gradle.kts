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

import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import dev.daymor.ultimanexus.jvm.gradle.config.PropertyKeys
import dev.daymor.ultimanexus.jvm.gradle.util.ByteBuddyAgentArgumentProvider
import dev.daymor.ultimanexus.jvm.gradle.util.ContextBootingTestSlots
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.Fallbacks
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibraryOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.DependencyUtils.getLibsCatalogOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyAsBoolean
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyAsInt
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.util.TestTimeouts

/**
 * Configurable Test Suites Plugin
 * ===============================
 * Creates multiple test suites from configuration. Supports both extension DSL
 * and gradle.properties configuration.
 *
 * Default suites: integrationTest, functionalTest, performanceTest
 *
 * Extension configuration (build.gradle.kts):
 * ```kotlin
 * testSuites {
 *     suites.set(listOf("integrationTest", "functionalTest", "smokeTest", "e2eTest"))
 *
 *     // Global defaults (inherited by all suites)
 *     maxHeapSize.set("2g")
 *     useByteBuddyAgent.set(true)
 *     useJacoco.set(true)
 *
 *     // Per-suite configuration
 *     suiteConfig("performanceTest") {
 *         useByteBuddyAgent.set(false)
 *         useJacoco.set(false)
 *     }
 *     suiteConfig("smokeTest") {
 *         maxParallelForks.set(1)
 *     }
 * }
 * ```
 *
 * Properties configuration (gradle.properties):
 * ```properties
 * test.suites=integrationTest,functionalTest,smokeTest,e2eTest
 * test.suite.performanceTest.useByteBuddyAgent=false
 * test.suite.performanceTest.useJacoco=false
 * test.suite.smokeTest.maxParallelForks=1
 * ```
 *
 * Container reuse (local iteration only — never enable on CI):
 * `-Ptest.containerReuse=true` passes a neutral `test.container.reuse=true` system property to the
 * context-booting suites' workers, which a test base managing a shared Testcontainers container reads to
 * mark it reusable so it survives the JVM. Off by default; a per-suite override is `test.suite.<name>.containerReuse`.
 *
 * Context-booting concurrency (build-wide):
 * `test.contextBootingConcurrency=N` lets at most N integrationTest/functionalTest tasks of the whole build
 * run at once, whatever `--max-workers` allows for other tasks. Requesting many projects' suites in one
 * invocation then configures the build once without starting more test JVMs than memory holds. Unset,
 * nothing is limited.
 *
 * Timeouts (a hung test fails instead of blocking the build):
 * every suite gets a JUnit Jupiter default timeout (system property `junit.jupiter.execution.timeout.default`,
 * covering test and lifecycle methods) and a Gradle `Test.timeout` as the outer net. Defaults: integrationTest
 * 5 min / 30 min, functionalTest 10 min / 60 min, performanceTest none. Change or disable with
 * `test.timeout.junit`, `test.timeout.gradle` or per suite `test.suite.<name>.timeout.junit` / `.timeout.gradle`
 * (`off` or `0` disables). See [TestTimeouts].
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     alias(libs.plugins.ultimanexus.jvm.test.test.suites)
 * }
 * ```
 */

plugins {
    java
    `jvm-test-suite`
    jacoco
}

interface TestSuiteConfigSpec {
    val useByteBuddyAgent: Property<Boolean>
    val useJacoco: Property<Boolean>
    val maxHeapSize: Property<String>
    val maxParallelForks: Property<Int>
    val forkEvery: Property<Long>
    val showStandardStreams: Property<Boolean>
    val fileEncoding: Property<String>
    val containerReuse: Property<Boolean>
}

interface TestSuitesExtension {
    val suites: ListProperty<String>
    val maxHeapSize: Property<String>
    val maxParallelForks: Property<Int>
    val forkEvery: Property<Long>
    val showStandardStreams: Property<Boolean>
    val fileEncoding: Property<String>
    val useByteBuddyAgent: Property<Boolean>
    val useJacoco: Property<Boolean>
    val containerReuse: Property<Boolean>
    val suiteConfigs: NamedDomainObjectContainer<TestSuiteConfigSpec>

    fun suiteConfig(name: String, action: Action<TestSuiteConfigSpec>) {
        val config = suiteConfigs.maybeCreate(name)
        action.execute(config)
    }
}

val testSuitesExtension = extensions.create<TestSuitesExtension>("testSuites")

val defaultParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)

testSuitesExtension.maxHeapSize.convention(
    project.findPropertyOrNull(PropertyKeys.Test.MAX_HEAP_SIZE) ?: Defaults.TEST_MAX_HEAP_SIZE
)
testSuitesExtension.maxParallelForks.convention(
    project.findPropertyAsInt(PropertyKeys.Test.MAX_PARALLEL_FORKS, defaultParallelForks)
)
testSuitesExtension.forkEvery.convention(
    project.findPropertyOrNull(PropertyKeys.Test.FORK_EVERY)?.toLongOrNull() ?: Defaults.TEST_FORK_EVERY
)
testSuitesExtension.showStandardStreams.convention(
    project.findPropertyAsBoolean(PropertyKeys.Test.SHOW_STANDARD_STREAMS, true)
)
testSuitesExtension.fileEncoding.convention(
    project.findPropertyOrNull(PropertyKeys.Test.FILE_ENCODING) ?: Defaults.FILE_ENCODING
)
testSuitesExtension.useByteBuddyAgent.convention(
    project.findPropertyAsBoolean(PropertyKeys.Test.USE_BYTE_BUDDY_AGENT, true)
)
testSuitesExtension.useJacoco.convention(
    project.findPropertyAsBoolean(PropertyKeys.Test.USE_JACOCO, true)
)
testSuitesExtension.containerReuse.convention(
    project.findPropertyAsBoolean(PropertyKeys.Test.CONTAINER_REUSE, false)
)

val suitesFromProps = project.findPropertyOrNull(PropertyKeys.Test.SUITES)
    ?.split(",")
    ?.map { it.trim() }
    ?.filter { it.isNotBlank() }

testSuitesExtension.suites.convention(suitesFromProps ?: Defaults.DEFAULT_TEST_SUITES)

val byteBuddyAgent: Configuration =
    configurations.findByName(Defaults.ConfigurationName.BYTE_BUDDY_AGENT)
        ?: configurations.create(Defaults.ConfigurationName.BYTE_BUDDY_AGENT)

val libs: VersionCatalog? = getLibsCatalogOrNull(project)

dependencies {
    Defaults.ConfigurationName.BYTE_BUDDY_AGENT(
        libs?.let { getLibraryOrNull(it, "byte-buddy-agent") } ?: Fallbacks.BYTE_BUDDY_AGENT
    )
}

fun getSuiteProperty(suiteName: String, property: String): String? =
    project.findPropertyOrNull("${PropertyKeys.Test.SUITE_PREFIX}$suiteName.$property")

fun getSuiteBooleanProperty(suiteName: String, property: String, default: Boolean): Boolean =
    getSuiteProperty(suiteName, property)?.toBoolean() ?: default

fun getSuiteIntProperty(suiteName: String, property: String, default: Int): Int =
    getSuiteProperty(suiteName, property)?.toIntOrNull() ?: default

val suiteNames = testSuitesExtension.suites.get()

val contextBootingSlots: Provider<ContextBootingTestSlots>? =
    providers.gradleProperty(PropertyKeys.Test.CONTEXT_BOOTING_CONCURRENCY).orNull?.toIntOrNull()?.let { slots ->
        gradle.sharedServices.registerIfAbsent("contextBootingTestSlots", ContextBootingTestSlots::class) {
            maxParallelUsages = slots
        }
    }

suiteNames.forEach { suiteName ->
    val suiteConfig = testSuitesExtension.suiteConfigs.findByName(suiteName)

    val defaultByteBuddy = if (suiteName in Defaults.SUITES_WITHOUT_BYTEBUDDY) false
    else testSuitesExtension.useByteBuddyAgent.get()
    val useByteBuddy = suiteConfig?.useByteBuddyAgent?.orNull
        ?: getSuiteBooleanProperty(suiteName, "useByteBuddyAgent", defaultByteBuddy)

    val defaultHeap = if (suiteName in Defaults.CONTEXT_BOOTING_SUITES) Defaults.CONTEXT_TEST_MAX_HEAP_SIZE
    else testSuitesExtension.maxHeapSize.get()
    val maxHeap = suiteConfig?.maxHeapSize?.orNull
        ?: getSuiteProperty(suiteName, "maxHeapSize")
        ?: project.findPropertyOrNull(PropertyKeys.Test.MAX_HEAP_SIZE)
        ?: defaultHeap

    val parallelForks = suiteConfig?.maxParallelForks?.orNull
        ?: getSuiteIntProperty(suiteName, "maxParallelForks", testSuitesExtension.maxParallelForks.get())

    val defaultForkEvery = when {
        suiteName == "performanceTest" -> 1L
        suiteName in Defaults.CONTEXT_BOOTING_SUITES -> Defaults.CONTEXT_TEST_FORK_EVERY
        else -> testSuitesExtension.forkEvery.get()
    }
    val forkEveryClasses = suiteConfig?.forkEvery?.orNull
        ?: getSuiteProperty(suiteName, "forkEvery")?.toLongOrNull()
        ?: defaultForkEvery

    val showStreams = suiteConfig?.showStandardStreams?.orNull
        ?: getSuiteBooleanProperty(suiteName, "showStandardStreams", testSuitesExtension.showStandardStreams.get())

    val encoding = suiteConfig?.fileEncoding?.orNull
        ?: getSuiteProperty(suiteName, "fileEncoding")
        ?: testSuitesExtension.fileEncoding.get()

    val defaultJacoco = if (suiteName in Defaults.SUITES_WITHOUT_JACOCO) false
    else testSuitesExtension.useJacoco.get()
    val useJacoco = suiteConfig?.useJacoco?.orNull
        ?: getSuiteBooleanProperty(suiteName, "useJacoco", defaultJacoco)

    val timeouts = TestTimeouts.resolve(suiteName) { key -> project.findPropertyOrNull(key) }

    val containerReuse = (suiteName in Defaults.CONTEXT_BOOTING_SUITES) && (
        suiteConfig?.containerReuse?.orNull
            ?: getSuiteBooleanProperty(suiteName, "containerReuse", testSuitesExtension.containerReuse.get())
        )

    testing.suites.register<JvmTestSuite>(suiteName) {
        useJUnitJupiter()
        extensions.extraProperties["useJacoco"] = useJacoco
        targets.named(suiteName) {
            testTask {
                group = Defaults.TaskGroup.VERIFICATION
                maxHeapSize = maxHeap
                maxParallelForks = parallelForks
                forkEvery = forkEveryClasses
                testLogging.showStandardStreams = showStreams
                systemProperty("file.encoding", encoding)

                if (suiteName in Defaults.CONTEXT_BOOTING_SUITES && contextBootingSlots != null) {
                    usesService(contextBootingSlots)
                }

                TestTimeouts.apply(this, timeouts)

                if (containerReuse) {
                    systemProperty(Defaults.CONTAINER_REUSE_SYSTEM_PROPERTY, "true")
                }

                if (useByteBuddy) {
                    jvmArgumentProviders.add(
                        objects.newInstance<ByteBuddyAgentArgumentProvider>().apply {
                            agentClasspath.from(byteBuddyAgent)
                        }
                    )
                }

                if (!useJacoco) {
                    extensions.configure<JacocoTaskExtension> {
                        isEnabled = false
                    }
                }

                if (suiteName == "performanceTest") {
                    exclude("**/jmh_generated/**")
                    systemProperty("jmh.ignoreLock", "true")
                }
            }
        }
    }

    dependencies {
        "${suiteName}Implementation"(dependencyFactory.createProjectDependency())
    }

    configurations.named("${suiteName}Implementation") {
        extendsFrom(configurations.getByName("testImplementation"))
    }
    configurations.named("${suiteName}CompileOnly") {
        extendsFrom(configurations.getByName("testCompileOnly"))
    }
    configurations.named("${suiteName}AnnotationProcessor") {
        extendsFrom(configurations.getByName("testAnnotationProcessor"))
    }
}
