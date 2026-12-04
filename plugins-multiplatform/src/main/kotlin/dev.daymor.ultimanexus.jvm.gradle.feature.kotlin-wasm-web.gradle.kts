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
import dev.daymor.ultimanexus.jvm.gradle.generate.GenerateTextFilesTask
import dev.daymor.ultimanexus.jvm.gradle.icons.AppIconsWiring
import dev.daymor.ultimanexus.jvm.gradle.icons.IconPlatform
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyAsInt
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import dev.daymor.ultimanexus.jvm.gradle.web.DevProxy
import dev.daymor.ultimanexus.jvm.gradle.web.GenerateWebPageTask
import dev.daymor.ultimanexus.jvm.gradle.web.GeneratedWebIcons
import dev.daymor.ultimanexus.jvm.gradle.web.OAuthCallbackPage
import dev.daymor.ultimanexus.jvm.gradle.web.WebApplicationPage
import dev.daymor.ultimanexus.jvm.gradle.web.WebFonts
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

/**
 * Plugin: dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-wasm-web
 *
 * Makes a WebAssembly target servable. A `wasmJs` target configured with
 * `browser()` and `binaries.executable()` compiles and bundles, but produces no
 * page to open: without an `index.html` naming the generated script there is
 * nothing for a browser to load, so the build succeeds and the application still
 * cannot be run. This plugin supplies that page and a task that assembles the
 * servable output.
 *
 * It is a self-contained convention plugin with no dependency on any particular
 * framework or set of modules — it wires only the Kotlin/Wasm browser output, so
 * it works on any Compose or DOM-based web application.
 *
 * What it does:
 *   - **Generates `index.html`** with a full-viewport canvas, so an application
 *     accepting the defaults writes no HTML at all. A module that ships its own
 *     `src/wasmJsMain/resources/index.html` keeps it — the generated one is only
 *     contributed when none is present, so anything the properties below do not
 *     cover, such as a favicon, is added by writing the file.
 *   - Names the bundle after the module (`…outputFileName`), so two applications
 *     served from one host do not overwrite each other's script.
 *   - Adds a `webDistribution` task that assembles the servable directory, and
 *     reports where it is.
 *   - **Preloads the fonts named by `ultimaNexusJvm.web.fonts`.** Compose on
 *     WebAssembly draws through Skia with a small bundled Latin set and no access
 *     to system fonts, so any non-Latin text renders as replacement boxes until a
 *     covering face is loaded. Naming the file here fetches it in parallel with
 *     the bundle, so it is available before the first frame; the application still
 *     registers it, which on Compose means `LocalFontFamilyResolver`.
 *
 *   - **Declares the icon, manifest and theme colour** named by `ultimaNexusJvm.web.icon` (a list),
 *     `…manifest`, `…appleTouchIcon` and `…themeColor` in the page head, so the browser, crawlers
 *     and link previews see them before the bundle runs. Each is optional.
 *
 * Configure with `ultimaNexusJvm.web.title`, `…outputFileName`, `…target`,
 * `…devServerPort`, `…fonts`, `…icon`, `…manifest`, `…appleTouchIcon` and `…themeColor`.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("dev.daymor.ultimanexus.jvm.gradle.feature.kotlin-wasm-web")
 * }
 * ```
 */

plugins {
    id("dev.daymor.ultimanexus.jvm.gradle.base.repositories")
}

val webTarget = project.findPropertyOrNull(PropertyKeys.WebApp.TARGET) ?: Defaults.WebApp.DEFAULT_TARGET

val pageTitle = project.findPropertyOrNull(PropertyKeys.WebApp.TITLE) ?: project.name

val bundleFileName = project.findPropertyOrNull(PropertyKeys.WebApp.OUTPUT_FILE_NAME)
    ?: WebApplicationPage.scriptFileNameFor(project.name)

val handWrittenPage = layout.projectDirectory.file("src/${webTarget}Main/resources/index.html").asFile

val preloadedFonts = WebFonts.parse(project.findPropertyOrNull(PropertyKeys.WebApp.FONTS))

val webIcons = AppIconsWiring.register(project, IconPlatform.WEB, pageTitle)

val declaredIcons = (
    project.findPropertyOrNull(PropertyKeys.WebApp.ICON)
        ?: GeneratedWebIcons.ICON_LINKS.takeIf { webIcons != null }
        ?: ""
    )
    .split(',')
    .map(String::trim)
    .filter(String::isNotEmpty)

val generatePage = tasks.register<GenerateWebPageTask>("generateWebIndexPage") {
    group = Defaults.TaskGroup.BUILD
    description = "Generates the index.html that loads the WebAssembly bundle."

    title.set(pageTitle)
    scriptFileName.set(bundleFileName)
    fonts.set(preloadedFonts)
    icons.set(declaredIcons)
    manifest.set(project.findPropertyOrNull(PropertyKeys.WebApp.MANIFEST) ?: GeneratedWebIcons.MANIFEST.takeIf { webIcons != null })
    appleTouchIcon.set(
        project.findPropertyOrNull(PropertyKeys.WebApp.APPLE_TOUCH_ICON) ?: GeneratedWebIcons.APPLE_TOUCH_ICON.takeIf { webIcons != null },
    )
    themeColor.set(
        project.findPropertyOrNull(PropertyKeys.WebApp.THEME_COLOR)
            ?: (project.findPropertyOrNull(PropertyKeys.Icons.THEME_COLOR)
                ?: project.findPropertyOrNull(PropertyKeys.Icons.BACKGROUND_COLOR)
                ?: AppIconsWiring.DEFAULT_BACKGROUND).takeIf { webIcons != null },
    )
    page.set(layout.buildDirectory.file("generated/web/index.html"))
}

val serveOAuthCallback = project.findPropertyOrNull(PropertyKeys.WebApp.OAUTH_CALLBACK).toBoolean()

val handWrittenCallback = layout.projectDirectory.file("src/${webTarget}Main/resources/${Defaults.WebApp.OAUTH_CALLBACK_FILE}").asFile

val generateOAuthCallback = if (serveOAuthCallback) {
    val channel = OAuthCallbackPage.channel(
        project.findPropertyOrNull(PropertyKeys.WebApp.OAUTH_CALLBACK_CHANNEL) ?: Defaults.WebApp.DEFAULT_OAUTH_CALLBACK_CHANNEL,
    )

    tasks.register<GenerateTextFilesTask>("generateOAuthCallbackPage") {
        group = Defaults.TaskGroup.BUILD
        description = "Generates ${Defaults.WebApp.OAUTH_CALLBACK_FILE}, the page a provider sign-in ends in."

        files.put(Defaults.WebApp.OAUTH_CALLBACK_FILE, OAuthCallbackPage.render(pageTitle, channel))
        outputDirectory.set(layout.buildDirectory.dir("generated/web-oauth"))
    }
} else {
    null
}

plugins.withId("org.jetbrains.kotlin.multiplatform") {
    extensions.configure<KotlinMultiplatformExtension> {
        sourceSets.named("${webTarget}Main") {
            if (!handWrittenPage.exists()) {
                resources.srcDir(generatePage.map { task -> task.outputs.files.singleFile.parentFile })
            }
            generateOAuthCallback?.takeIf { !handWrittenCallback.exists() }?.let { callback ->
                resources.srcDir(callback.map { task -> task.outputDirectory.get().asFile })
            }
            webIcons?.let { icons -> resources.srcDir(icons.map { task -> task.outputDirectory.get().asFile }) }
        }
    }
}

val devServerPort = project.findPropertyAsInt(PropertyKeys.WebApp.DEV_SERVER_PORT, Defaults.WebApp.DEFAULT_DEV_SERVER_PORT)

val devProxyContexts = DevProxy.parseContexts(
    project.findPropertyOrNull(PropertyKeys.WebApp.DEV_PROXY_CONTEXT) ?: Defaults.WebApp.DEFAULT_DEV_PROXY_CONTEXT,
).let { contexts ->
    if (contexts.isNotEmpty() && serveOAuthCallback) (contexts + Defaults.WebApp.SIGN_IN_PROXY_CONTEXTS).distinct() else contexts
}

val devProxyTarget = DevProxy.parseTarget(
    project.findPropertyOrNull(PropertyKeys.WebApp.DEV_PROXY_TARGET) ?: Defaults.WebApp.DEFAULT_DEV_PROXY_TARGET,
)

tasks.withType<KotlinWebpack>().configureEach {
    val existing = devServerProperty.orNull ?: KotlinWebpackConfig.DevServer()
    val forwardings = existing.proxy?.toMutableList() ?: mutableListOf()

    if (devProxyContexts.isNotEmpty()) {
        forwardings.add(
            KotlinWebpackConfig.DevServer.Proxy(
                context = devProxyContexts.toMutableList(),
                target = devProxyTarget,
                changeOrigin = true,
            ),
        )
    }

    devServerProperty.set(existing.copy(port = devServerPort, proxy = forwardings.ifEmpty { null }))
}

val distributionTask = "${webTarget}BrowserDistribution"

tasks.register("webDistribution") {
    group = Defaults.TaskGroup.BUILD
    description =
        "Assembles the servable web output — the bundle plus the page that loads it — into " +
            "build/dist/$webTarget/productionExecutable."

    dependsOn(distributionTask)
}

logger.info("Web application '{}' will load {}", pageTitle, bundleFileName)
