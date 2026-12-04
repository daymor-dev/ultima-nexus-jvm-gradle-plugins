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

package dev.daymor.ultimanexus.jvm.gradle.web

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Writes the page that loads a WebAssembly bundle.
 *
 * A named task class rather than an ad-hoc `register { doLast { … } }`: an
 * action defined in a precompiled script plugin captures the script object, and
 * the configuration cache cannot serialize that — it fails the build with
 * "cannot serialize Gradle script object references", naming the task rather
 * than the closure. Inputs declared as properties also let Gradle skip the task
 * when neither the title nor the bundle name has changed.
 */
@DisableCachingByDefault(because = "Writing a small file from two strings is cheaper than fetching it from a cache")
abstract class GenerateWebPageTask : DefaultTask() {

    /** The document title, shown in the browser tab. */
    @get:Input
    abstract val title: Property<String>

    /** The generated bundle's file name, loaded relative to the page. */
    @get:Input
    abstract val scriptFileName: Property<String>

    /**
     * Font files to preload, relative to the page.
     *
     * Compose on WebAssembly draws through Skia with a small bundled Latin set and no access to
     * system fonts, so non-Latin text renders as replacement boxes until a covering face is loaded.
     * Preloading fetches it in parallel with the bundle, so it is there before the first frame.
     */
    @get:Input
    abstract val fonts: ListProperty<String>

    /** The icon links, each `file` or `file|sizes`, relative to the page; empty for none. */
    @get:Input
    abstract val icons: ListProperty<String>

    /** The web manifest link href; unset for none. */
    @get:Input
    @get:Optional
    abstract val manifest: Property<String>

    /** The apple-touch-icon link href; unset for none. */
    @get:Input
    @get:Optional
    abstract val appleTouchIcon: Property<String>

    /** The theme-color meta content; unset for none. */
    @get:Input
    @get:Optional
    abstract val themeColor: Property<String>

    /** Where the page is written. */
    @get:OutputFile
    abstract val page: RegularFileProperty

    /** Writes the page. */
    @TaskAction
    fun generate() {
        val target = page.get().asFile
        target.parentFile.mkdirs()
        val head = WebPageHead(
            icons = icons.get().map(WebIcon::parse),
            manifest = manifest.orNull,
            appleTouchIcon = appleTouchIcon.orNull,
            themeColor = themeColor.orNull,
        )
        target.writeText(WebApplicationPage.render(title.get(), scriptFileName.get(), fonts.get(), head))
    }
}
