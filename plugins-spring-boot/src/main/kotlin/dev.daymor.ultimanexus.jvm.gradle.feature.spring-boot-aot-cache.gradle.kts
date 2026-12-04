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

import dev.daymor.ultimanexus.jvm.gradle.util.DockerComposeServices
import org.gradle.api.tasks.JavaExec
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.specs.Spec
import org.gradle.jvm.toolchain.JavaToolchainService

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.spring-boot-aot-cache
 *
 * Builds a JVM AOT cache for the packaged application, cutting startup time
 * without a native image and without touching application code.
 *
 * The JVM loads, links and initialises the same classes on every start. The
 * AOT cache (JEP 483 / 514, Java 24+) records that work once and replays it,
 * which for a Spring application — thousands of classes before the first
 * request — is the single largest startup win available on the JVM. Combined
 * with Spring's own AOT processing it roughly halves startup.
 *
 * Four tasks, matching the sequence the Spring Boot reference describes:
 *
 * - `extractBootJar` — unpacks the executable jar into the exploded layout
 *   (`java -Djarmode=tools -jar app.jar extract`). The cache is tied to a
 *   classpath, so it is only usable against this extracted form.
 * - `aotCacheTrainingRun` — starts the application with `-XX:AOTCacheOutput`
 *   and `-Dspring.context.exit=onRefresh`, so it builds the context, writes
 *   the cache, and exits without serving traffic.
 * - `aotCache` — the lifecycle task producing `build/aot-cache/app.aot`.
 * - `aotRun` — starts the packaged application with both optimisations.
 *
 * The two optimisations are independent and MULTIPLY, which is why both the
 * training run and `aotRun` set `-Dspring.aot.enabled=true`: Spring AOT
 * replaces reflective bean definitions with generated code, and the JVM cache
 * replays the class loading and linking that generated code still performs.
 * They must agree — Spring's AOT context loads a different set of classes from
 * the reflective one, so a cache trained without the flag misses on nearly
 * every lookup of a run that sets it. Turn the pairing off with
 * `aotCacheConfig { springAotEnabled = false }`.
 *
 * Run it with:
 * ```
 * ./gradlew aotRun
 * ```
 *
 * The cache is a pure optimisation: a JVM given a stale or unreadable cache
 * warns and runs normally, so a rebuilt application is never broken by one.
 * It is deliberately NOT wired into `build` — a training run boots the whole
 * context, which is too slow for every compile and needs any runtime
 * dependency the context touches to be reachable.
 *
 * Requires a JDK that supports the AOT cache; on an older toolchain the tasks
 * report why they were skipped instead of failing the build.
 *
 * The training run boots the PACKAGED application, so every service that
 * application's context touches has to be reachable while it runs. Spring
 * Boot's Docker Compose support cannot supply them: it is a `developmentOnly`
 * dependency and is deliberately absent from the packaged jar. So when the
 * project ships a `docker-compose.yaml`, this plugin starts it, discovers the
 * host port Docker published, and points the training run at it — the same
 * services `bootRun` would have had, with nothing to configure. A compose file
 * that pins no host port is the reason the port has to be discovered rather
 * than assumed.
 *
 * Override any of it when the defaults do not fit:
 *
 * ```kotlin
 * aotCacheConfig {
 *     composeFile = "docker-compose.yaml"  // default; set empty to opt out
 *     databaseService = "database"          // the service the datasource points at
 *     trainingJvmArgs = listOf("-Dsome.extra=value")
 * }
 * ```
 *
 * Both `spring.datasource.url` and `spring.r2dbc.url` are rewritten when the application declares
 * them, so a reactive application — and one that serves over R2DBC while migrating over JDBC — is
 * pointed at the running container the same way a blocking one is.
 *
 * A run that fails part-way still writes a cache, but one trained on a context
 * that never finished refreshing — smaller than a complete one, and worth less.
 * Check the task succeeded rather than only that the file exists.
 */
plugins {
    java
    id("org.springframework.boot")
}

abstract class AotCacheConfigExtension {
    /** The name of the generated cache file. */
    abstract val cacheFileName: Property<String>

    /** Extra JVM arguments for the training run. */
    abstract val trainingJvmArgs: ListProperty<String>

    /**
     * The Docker Compose file whose services the training run needs, relative
     * to the project directory. Defaults to the file Spring Boot's own Docker
     * Compose support looks for, and is ignored when no such file exists. Set
     * it to an empty string to opt out and supply the services some other way.
     */
    abstract val composeFile: Property<String>

    /**
     * The compose service the application's datasource addresses. Its published
     * host port is discovered and passed to the training run, since a compose
     * file that pins no host port has one only once it is running.
     */
    abstract val databaseService: Property<String>

    /**
     * The port [databaseService] listens on inside its container. Only the host
     * side is discovered; the container side is a property of the image.
     */
    abstract val databasePort: Property<Int>

    /** Spring profiles to activate for the training run. */
    abstract val trainingProfiles: ListProperty<String>

    /**
     * Whether the application runs with Spring's AOT-generated context.
     *
     * The two optimisations are independent and multiply: Spring AOT replaces
     * reflective bean definitions with generated code, and the JVM cache replays
     * the class loading and linking that code still performs. Enabled by default
     * because `bootJar` already packages the generated sources, so an application
     * that does not switch it on ships them unused.
     */
    abstract val springAotEnabled: Property<Boolean>
}

val config = extensions.create<AotCacheConfigExtension>("aotCacheConfig")
config.cacheFileName.convention("app.aot")
config.springAotEnabled.convention(true)
config.composeFile.convention("docker-compose.yaml")
config.databaseService.convention("database")
config.databasePort.convention(DockerComposeServices.DEFAULT_DATABASE_PORT)

/** The Java release that introduced the AOT cache flags. */
val minimumAotCacheJavaVersion = 24

/**
 * The properties that can name the application's database.
 *
 * Both, not one: a blocking application sets `spring.datasource.url`, a reactive one sets
 * `spring.r2dbc.url`, and an application that serves reactively while migrating over JDBC sets
 * BOTH and needs both rewritten. Rewriting only the blocking property left a reactive application
 * pointing at the compose-internal hostname, which does not resolve from outside the network, so
 * the training run reached context refresh and then failed to connect — writing a cache trained on
 * an incomplete context.
 */
val DATASOURCE_URL_KEYS = listOf("spring.datasource.url", "spring.r2dbc.url")

/** Matches the host and port of a database URL, whatever the compose network named the host. */
val PORT_PATTERN = Regex("://[^/]+/")

/** Used when the project states no datasource of its own. */
val DEFAULT_DATASOURCE_URL = "jdbc:postgresql://localhost:{port}/postgres"

class ExtractArguments(
    private val jarFile: Provider<RegularFile>,
    private val destination: Provider<Directory>,
) : CommandLineArgumentProvider {

    override fun asArguments(): Iterable<String> = listOf(
        "-Djarmode=tools",
        "-jar", jarFile.get().asFile.absolutePath,
        "extract", "--force",
        "--destination", destination.get().asFile.absolutePath
    )
}

class TrainingArguments(
    private val cacheFile: Provider<RegularFile>,
    private val extracted: Provider<Directory>,
    private val jarName: Provider<String>,
    private val extraArgs: ListProperty<String>,
    private val profiles: ListProperty<String>,
    private val springAot: Property<Boolean>,
    private val compose: Provider<File>,
    private val databaseService: Property<String>,
    private val databasePort: Property<Int>,
    private val datasourceUrls: Provider<Map<String, String>>,
) : CommandLineArgumentProvider {

    override fun asArguments(): Iterable<String> = buildList {
        add("-XX:AOTCacheOutput=" + cacheFile.get().asFile.absolutePath)
        if (springAot.get()) {
            add("-Dspring.aot.enabled=true")
        }
        add("-Dspring.context.exit=onRefresh")
        profiles.get().takeIf { it.isNotEmpty() }?.let {
            add("-Dspring.profiles.active=" + it.joinToString(","))
        }
        addAll(composeArguments())
        addAll(extraArgs.get())
        add("-jar")
        add(extracted.get().asFile.resolve(jarName.get()).absolutePath)
    }

    private fun composeArguments(): List<String> =
        ComposeBackedRun.arguments(compose, databaseService, databasePort, datasourceUrls)
}

/**
 * Starts the services a packaged run needs and says where they ended up.
 *
 * The packaged jar carries no Docker Compose support — it is a `developmentOnly`
 * dependency — so anything running that jar has to be told. Shared by the
 * training run and by `aotRun`: a cache trained against a database is useless
 * if the run that consumes it cannot reach one, and the two diverging is
 * exactly the bug this consolidation removes.
 *
 * Silent when there is no compose file or Docker is unreachable: the run then
 * fails on its own terms, which is a clearer signal than refusing to configure
 * arguments at all.
 */
object ComposeBackedRun {

    /** The packaged jar has no compose support; saying so avoids a misleading failure. */
    private const val DISABLE_COMPOSE = "-Dspring.docker.compose.enabled=false"

    /** Replaced with the host port Docker published for the database service. */
    private const val PORT_TOKEN = "{port}"

    fun arguments(
        compose: Provider<File>,
        databaseService: Property<String>,
        databasePort: Property<Int>,
        datasourceUrls: Provider<Map<String, String>>,
    ): List<String> {
        val file = compose.orNull ?: return emptyList()

        if (!DockerComposeServices.up(file)) {
            return emptyList()
        }
        val port = DockerComposeServices.mappedPort(file, databaseService.get(), databasePort.get())
            ?: return listOf(DISABLE_COMPOSE)
        return buildList {
            add(DISABLE_COMPOSE)
            datasourceUrls.get().forEach { (key, url) -> add("-D$key=" + url.replace(PORT_TOKEN, "$port")) }
        }
    }
}

/** Starts the packaged application with both optimisations the build produced. */
class OptimizedRunArguments(
    private val cacheFile: Provider<RegularFile>,
    private val extracted: Provider<Directory>,
    private val jarName: Provider<String>,
    private val springAot: Property<Boolean>,
    private val compose: Provider<File>,
    private val databaseService: Property<String>,
    private val databasePort: Property<Int>,
    private val datasourceUrls: Provider<Map<String, String>>,
) : CommandLineArgumentProvider {

    override fun asArguments(): Iterable<String> = buildList {
        add("-XX:AOTCache=" + cacheFile.get().asFile.absolutePath)
        if (springAot.get()) {
            add("-Dspring.aot.enabled=true")
        }
        addAll(ComposeBackedRun.arguments(compose, databaseService, databasePort, datasourceUrls))
        add("-jar")
        add(extracted.get().asFile.resolve(jarName.get()).absolutePath)
    }
}

/** Named rather than a lambda: a SAM lambda here closes over the script instance. */
class AotCacheSupported(private val supported: Boolean) : Spec<Task> {

    override fun isSatisfiedBy(element: Task): Boolean = supported
}

val outputDir = layout.buildDirectory.dir("aot-cache")
val extractedDir = outputDir.map { it.dir("app") }

val javaToolchains = extensions.getByType<JavaToolchainService>()
val javaExtension = extensions.getByType<JavaPluginExtension>()
val toolchainLauncher = javaToolchains.launcherFor(javaExtension.toolchain)

val bootJarTask = tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar")

val configuredJavaVersion = javaExtension.toolchain.languageVersion.orNull
    ?: JavaLanguageVersion.of(JavaVersion.current().majorVersion)
val aotCacheSupported = configuredJavaVersion.asInt() >= minimumAotCacheJavaVersion

val composeFileProvider = config.composeFile.map { layout.projectDirectory.file(it).asFile }
    .filter { it.isFile }

val datasourceUrlTemplates = providers.provider {
    val properties = layout.projectDirectory.file("src/main/resources/application.properties").asFile
    val lines = properties.takeIf { it.isFile }?.readLines().orEmpty()
    val configured = DATASOURCE_URL_KEYS.mapNotNull { key ->
        lines.firstOrNull { it.trimStart().startsWith("$key ") || it.trimStart().startsWith("$key=") }
            ?.substringAfter('=')
            ?.trim()
            ?.let { key to PORT_PATTERN.replace(it, "://localhost:{port}/") }
    }.toMap()
    configured.ifEmpty { mapOf(DATASOURCE_URL_KEYS.first() to DEFAULT_DATASOURCE_URL) }
}

val extractBootJar =
    tasks.register<JavaExec>("extractBootJar") {
        group = "build"
        description = "Extracts the executable jar into the layout an AOT cache can be built against."

        dependsOn(bootJarTask)
        javaLauncher.set(toolchainLauncher)

        val jarFile = bootJarTask.flatMap { it.archiveFile }
        val destination = extractedDir

        inputs.file(jarFile).withPropertyName("bootJar")
        outputs.dir(destination).withPropertyName("extracted")

        mainClass.set("-jar")
        argumentProviders.add(ExtractArguments(jarFile, destination))
    }

val aotCacheTrainingRun =
    tasks.register<JavaExec>("aotCacheTrainingRun") {
        group = "build"
        description = "Starts the application once so the JVM can record an AOT cache, then exits."

        dependsOn(extractBootJar)
        javaLauncher.set(toolchainLauncher)

        val cacheFile = outputDir.zip(config.cacheFileName) { dir, name -> dir.file(name) }
        val extracted = extractedDir
        val jarName = bootJarTask.flatMap { it.archiveFileName }
        val extraArgs = config.trainingJvmArgs
        val profiles = config.trainingProfiles
        val springAot = config.springAotEnabled

        inputs.dir(extracted).withPropertyName("extracted")
        outputs.file(cacheFile).withPropertyName("aotCache")

        mainClass.set("-jar")
        argumentProviders.add(
            TrainingArguments(
                cacheFile, extracted, jarName, extraArgs, profiles, springAot,
                composeFileProvider, config.databaseService, config.databasePort, datasourceUrlTemplates
            )
        )
    }

val aotCache =
    tasks.register("aotCache") {
        group = "build"
        description = "Builds a JVM AOT cache for the packaged application, cutting startup time."

        dependsOn(aotCacheTrainingRun)
    }

tasks.register<JavaExec>("aotRun") {
    group = "application"
    description = "Runs the packaged application with the AOT cache and Spring's AOT context."

    dependsOn(aotCache)
    javaLauncher.set(toolchainLauncher)

    val cacheFile = outputDir.zip(config.cacheFileName) { dir, name -> dir.file(name) }
    val extracted = extractedDir
    val jarName = bootJarTask.flatMap { it.archiveFileName }
    val springAot = config.springAotEnabled

    mainClass.set("-jar")
    argumentProviders.add(
        OptimizedRunArguments(
            cacheFile, extracted, jarName, springAot,
            composeFileProvider, config.databaseService, config.databasePort, datasourceUrlTemplates
        )
    )

    onlyIf("the AOT cache needs Java $minimumAotCacheJavaVersion or later", AotCacheSupported(aotCacheSupported))
}

listOf(extractBootJar, aotCacheTrainingRun).forEach { task ->
    task.configure {
        onlyIf(
            "the AOT cache needs Java $minimumAotCacheJavaVersion or later",
            AotCacheSupported(aotCacheSupported)
        )
    }
}
