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

package dev.daymor.ultimanexus.jvm.gradle.icons

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.awt.Color
import java.io.File

/**
 * Generates the icon set of one platform from SVG files.
 *
 * Rasterising is done with Batik in a private classloader ([IsolatedSvgRasteriser]) over [rasteriserClasspath], which
 * the build resolves only when this task exists; no native tool, no network at configuration time, no code from the
 * SVG. Output is deterministic for the same inputs, so the task is cacheable.
 */
@CacheableTask
abstract class GenerateAppIconsTask : DefaultTask() {

    /** The complete icon artwork, square. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    /** Optional artwork for the adaptive icon's foreground layer; [source] when unset. */
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val foregroundSource: RegularFileProperty

    /** Optional artwork for the adaptive background layer and the fill behind flattened icons; the colour when unset. */
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val backgroundSource: RegularFileProperty

    /** Optional one-colour artwork for the themed icon layer (Android 13 and later); none planned when unset. */
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val monochromeSource: RegularFileProperty

    /** `ANDROID`, `WEB` or `DESKTOP`. */
    @get:Input
    abstract val platform: Property<IconPlatform>

    /** `#RRGGBB`: the adaptive icon's background layer and the fill of targets that cannot be transparent. */
    @get:Input
    abstract val backgroundColor: Property<String>

    /** `#RRGGBB`: the web manifest's theme colour. */
    @get:Input
    abstract val themeColor: Property<String>

    /** The application name written into the web manifest. */
    @get:Input
    abstract val applicationName: Property<String>

    /** The explicit short name for the web manifest; derived from the name when unset. */
    @get:Input
    @get:Optional
    abstract val shortName: Property<String>

    /** The Batik jars. */
    @get:Classpath
    abstract val rasteriserClasspath: ConfigurableFileCollection

    /** Where the set is written; cleaned first. */
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    /** Writes the set. */
    @TaskAction
    fun generate() {
        val target = platform.get()
        val background = HexColor.parse(backgroundColor.get(), "ultimaNexusJvm.icons.backgroundColor")
        val theme = HexColor.parse(themeColor.get(), "ultimaNexusJvm.icons.themeColor")
        val main = read(source.get().asFile, "ultimaNexusJvm.icons.source")
        val foreground = foregroundSource.orNull?.asFile?.let { read(it, "ultimaNexusJvm.icons.foregroundSource") } ?: main
        val backgroundImage = backgroundSource.orNull?.asFile?.let { read(it, "ultimaNexusJvm.icons.backgroundSource") }
        val names = ManifestNames.of(applicationName.get(), shortName.orNull)
        val monochrome = monochromeSource.orNull?.asFile?.let { read(it, "ultimaNexusJvm.icons.monochromeSource") }
        names.warning?.let { logger.warn(it) }
        val plan = IconPlan.of(target, monochrome != null, backgroundImage != null)
        val root = outputDirectory.get().asFile

        root.deleteRecursively()
        root.mkdirs()

        IsolatedSvgRasteriser(rasteriserClasspath.files).use { rasteriser ->
            val layers = mapOf(
                IconLayer.MAIN to main,
                IconLayer.FOREGROUND to foreground,
                IconLayer.MONOCHROME to monochrome,
                IconLayer.BACKGROUND to backgroundImage,
            )

            fun draw(svg: ByteArray, canvas: Int, scale: Double, round: Boolean, flatten: Boolean): ByteArray {
                val art = rasteriser.render(svg, IconCompositor.artworkPixels(canvas, scale))
                val fill = if (flatten) Color(background.rgb) else null
                val image = if (flatten && backgroundImage != null) rasteriser.render(backgroundImage, canvas) else null

                return IconCompositor.png(IconCompositor.compose(art, canvas, fill, round, image))
            }

            plan.pngs.forEach { spec ->
                val svg = checkNotNull(layers[spec.layer]) { "No source for the ${spec.layer} layer." }

                write(root, spec.path, draw(svg, spec.pixels, spec.scale, spec.round, spec.flatten))
            }
            plan.icoPath?.let { path ->
                write(root, path, DesktopIconContainers.ico(plan.icoSizes.associateWith { draw(main, it, 1.0, false, false) }))
            }
            plan.icnsPath?.let { path ->
                val chunks = DesktopIconContainers.ICNS_CHUNKS.map { (type, edge) -> type to draw(main, edge, 1.0, false, false) }

                write(root, path, DesktopIconContainers.icns(chunks))
            }
            writeDocuments(root, target, Documents(monochrome != null, backgroundImage != null, background, theme, main, names))
        }
    }

    private class Documents(
        val themed: Boolean,
        val backgroundImage: Boolean,
        val background: HexColor,
        val theme: HexColor,
        val svg: ByteArray,
        val names: ManifestNames,
    )

    private fun writeDocuments(root: File, target: IconPlatform, documents: Documents) {
        when (target) {
            IconPlatform.ANDROID -> {
                val adaptive = IconDocuments.androidAdaptiveIcon(documents.themed, documents.backgroundImage)

                write(root, "mipmap-anydpi-v26/ic_launcher.xml", adaptive.toByteArray())
                write(root, "mipmap-anydpi-v26/ic_launcher_round.xml", adaptive.toByteArray())
                if (!documents.backgroundImage) {
                    write(root, "values/ic_launcher_background.xml", IconDocuments.androidBackground(documents.background).toByteArray())
                }
            }
            IconPlatform.WEB -> {
                write(root, "favicon.svg", documents.svg)
                write(
                    root,
                    "manifest.webmanifest",
                    IconDocuments.webManifest(documents.names, documents.theme, documents.background).toByteArray(),
                )
            }
            IconPlatform.DESKTOP -> Unit
        }
    }

    private fun read(file: File, property: String): ByteArray {

        require(file.isFile) { "$property names '${file.path}', which is not a file." }

        val bytes = file.readBytes()

        SvgPreflight.check(bytes, property)
        return bytes
    }

    private fun write(root: File, relative: String, content: ByteArray) {
        val file = File(root, relative)

        file.parentFile.mkdirs()
        file.writeBytes(content)
    }
}
