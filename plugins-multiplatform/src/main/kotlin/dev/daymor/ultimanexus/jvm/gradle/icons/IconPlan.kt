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

/** The platform an icon set is generated for. */
enum class IconPlatform(val directoryName: String) {

    /** Launcher icons as an Android resource directory. */
    ANDROID("android-res"),

    /** Favicon, touch icon and web manifest icons, served beside the bundle. */
    WEB("web"),

    /** The installer icons the Compose desktop packaging takes. */
    DESKTOP("desktop"),
}

/** Which of the up to three SVG inputs a raster is drawn from. */
enum class IconLayer {

    /** The main source: a complete icon. */
    MAIN,

    /** The adaptive icon's foreground; the foreground source if given, else the main one. */
    FOREGROUND,

    /** The themed (monochrome) layer; only planned when a monochrome source is given. */
    MONOCHROME,

    /** The adaptive icon's background layer; only planned when a background source is given, else a colour is used. */
    BACKGROUND,
}

/**
 * One PNG of an icon set.
 *
 * @property path path under the platform's output directory, forward slashes.
 * @property pixels edge length of the square canvas.
 * @property layer the SVG drawn.
 * @property scale share of the canvas the artwork covers, centred; below 1.0 leaves a safe margin.
 * @property round clip canvas and artwork to a circle.
 * @property flatten fill the canvas with the background colour first, for targets that do not allow transparency.
 */
data class PngSpec(
    val path: String,
    val pixels: Int,
    val layer: IconLayer = IconLayer.MAIN,
    val scale: Double = 1.0,
    val round: Boolean = false,
    val flatten: Boolean = false,
)

/**
 * Everything one platform needs, as data.
 *
 * Planning is separate from drawing so the file names and sizes, which are the contract with the Android resource
 * system, the web manifest and the desktop packager, can be tested without a rasteriser.
 *
 * @property pngs the PNG files.
 * @property icoPath path of the `.ico` to assemble from [icoSizes], or `null`.
 * @property icoSizes the edge lengths packed into the `.ico`.
 * @property icnsPath path of the `.icns` to assemble, or `null`.
 */
data class IconPlan(
    val pngs: List<PngSpec>,
    val icoPath: String? = null,
    val icoSizes: List<Int> = emptyList(),
    val icnsPath: String? = null,
) {
    companion object {

        /** Android density buckets: name, legacy launcher edge in pixels, adaptive 108dp layer edge in pixels. */
        val ANDROID_DENSITIES: List<Triple<String, Int, Int>> = listOf(
            Triple("mdpi", 48, 108),
            Triple("hdpi", 72, 162),
            Triple("xhdpi", 96, 216),
            Triple("xxhdpi", 144, 324),
            Triple("xxxhdpi", 192, 432),
        )

        /** Share of a maskable web icon's canvas the artwork covers; the W3C safe zone is the inner 80 percent. */
        const val MASKABLE_SCALE: Double = 0.8

        /** The favicon sizes packed into `favicon.ico`. */
        val FAVICON_SIZES: List<Int> = listOf(16, 32, 48)

        /** The Linux installer icon. */
        const val DESKTOP_PNG_PATH: String = "icon.png"

        /** The Windows installer icon. */
        const val DESKTOP_ICO_PATH: String = "icon.ico"

        /** The macOS installer icon. */
        const val DESKTOP_ICNS_PATH: String = "icon.icns"

        private const val FAVICON_PNG = 32
        private const val APPLE_TOUCH = 180
        private const val PWA_SMALL = 192
        private const val PWA_LARGE = 512
        private const val DESKTOP_PNG = 512

        /**
         * The plan for a platform.
         *
         * @param platform the target.
         * @param monochrome whether a monochrome source exists, which adds the themed Android layer.
         * @param background whether a background source exists, which adds the Android adaptive background layer.
         * @return the plan.
         */
        fun of(platform: IconPlatform, monochrome: Boolean, background: Boolean = false): IconPlan = when (platform) {
            IconPlatform.ANDROID -> android(monochrome, background)
            IconPlatform.WEB -> web()
            IconPlatform.DESKTOP -> desktop()
        }

        private fun android(monochrome: Boolean, background: Boolean): IconPlan {

            val pngs = ANDROID_DENSITIES.flatMap { (density, legacy, adaptive) ->
                listOfNotNull(
                    PngSpec("mipmap-$density/ic_launcher.png", legacy),
                    PngSpec("mipmap-$density/ic_launcher_round.png", legacy, round = true),
                    PngSpec("mipmap-$density/ic_launcher_foreground.png", adaptive, IconLayer.FOREGROUND),
                    if (background) PngSpec("mipmap-$density/ic_launcher_background.png", adaptive, IconLayer.BACKGROUND) else null,
                    if (monochrome) PngSpec("mipmap-$density/ic_launcher_monochrome.png", adaptive, IconLayer.MONOCHROME) else null,
                )
            }
            return IconPlan(pngs)
        }

        private fun web(): IconPlan = IconPlan(
            pngs = listOf(
                PngSpec("favicon-32.png", FAVICON_PNG),
                PngSpec("apple-touch-icon.png", APPLE_TOUCH, flatten = true),
                PngSpec("icon-192.png", PWA_SMALL),
                PngSpec("icon-512.png", PWA_LARGE),
                PngSpec("icon-maskable-512.png", PWA_LARGE, scale = MASKABLE_SCALE, flatten = true),
            ),
            icoPath = "favicon.ico",
            icoSizes = FAVICON_SIZES,
        )

        private fun desktop(): IconPlan = IconPlan(
            pngs = listOf(PngSpec(DESKTOP_PNG_PATH, DESKTOP_PNG)),
            icoPath = DESKTOP_ICO_PATH,
            icoSizes = DesktopIconContainers.ICO_SIZES,
            icnsPath = DESKTOP_ICNS_PATH,
        )
    }
}
