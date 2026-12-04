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

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.ByteBuffer
import javax.imageio.ImageIO

/** Runs the task action itself, on the same rasteriser the build uses, over the fixture SVG. */
class GenerateAppIconsTaskTest {

    @TempDir
    lateinit var tempDir: File

    private fun task(
        platform: IconPlatform,
        monochrome: Boolean = false,
        svg: String = IconFixtures.SVG,
        background: Boolean = false,
        shortName: String? = null,
    ): GenerateAppIconsTask {

        val project = ProjectBuilder.builder().withProjectDir(File(tempDir, "project").also { it.mkdirs() }).build()
        val source = File(tempDir, "icon.svg").also { it.writeText(svg) }
        val mono = File(tempDir, "mono.svg").also { it.writeText(IconFixtures.MONOCHROME_SVG) }
        val generate = project.tasks.register("generateIcons", GenerateAppIconsTask::class.java).get()

        generate.platform.set(platform)
        generate.source.set(source)
        if (monochrome) generate.monochromeSource.set(mono)
        if (background) generate.backgroundSource.set(File(tempDir, "bg.svg").also { it.writeText(IconFixtures.BACKGROUND_SVG) })
        shortName?.let { generate.shortName.set(it) }
        generate.backgroundColor.set("#FFFFFF")
        generate.themeColor.set("#2B1B7E")
        generate.applicationName.set("Sample Application")
        generate.rasteriserClasspath.from(IconFixtures.classpath())
        generate.outputDirectory.set(File(tempDir, "out"))
        return generate
    }

    private fun out(path: String) = File(tempDir, "out/$path")

    @Test
    fun `android resources are written at the sizes of the plan, with round masks and adaptive xml`() {
        task(IconPlatform.ANDROID, monochrome = true).generate()

        val legacy = ImageIO.read(out("mipmap-mdpi/ic_launcher.png"))
        val round = ImageIO.read(out("mipmap-xxxhdpi/ic_launcher_round.png"))
        val foreground = ImageIO.read(out("mipmap-xhdpi/ic_launcher_foreground.png"))
        val themed = ImageIO.read(out("mipmap-mdpi/ic_launcher_monochrome.png"))

        assertThat(legacy.width).isEqualTo(48)
        assertThat(legacy.getRGB(1, 1)).isEqualTo(0xFF2B1B7E.toInt())
        assertThat(round.width).isEqualTo(192)
        assertThat(round.getRGB(0, 0) ushr 24).`as`("a round icon has transparent corners").isZero()
        assertThat(foreground.width).isEqualTo(216)
        assertThat(themed.width).isEqualTo(108)
        assertThat(themed.getRGB(0, 0) ushr 24).isZero()
        assertThat(out("mipmap-anydpi-v26/ic_launcher.xml").readText()).contains("<monochrome")
        assertThat(out("mipmap-anydpi-v26/ic_launcher_round.xml")).exists()
        assertThat(out("values/ic_launcher_background.xml").readText()).contains("#FFFFFF")
    }

    @Test
    fun `without a monochrome source no themed layer is written or referenced`() {
        task(IconPlatform.ANDROID).generate()

        assertThat(out("mipmap-mdpi/ic_launcher_monochrome.png")).doesNotExist()
        assertThat(out("mipmap-anydpi-v26/ic_launcher.xml").readText()).doesNotContain("monochrome")
    }

    @Test
    fun `web files carry the favicon, the flattened touch icon, the manifest and a copy of the svg`() {
        task(IconPlatform.WEB).generate()

        val touch = ImageIO.read(out("apple-touch-icon.png"))
        val maskable = ImageIO.read(out("icon-maskable-512.png"))

        assertThat(ImageIO.read(out("favicon-32.png")).width).isEqualTo(32)
        assertThat(touch.width).isEqualTo(180)
        assertThat(touch.getRGB(0, 0) ushr 24).`as`("flattened: opaque").isEqualTo(255)
        assertThat(maskable.getRGB(0, 0)).`as`("the margin shows the background colour").isEqualTo(0xFFFFFFFF.toInt())
        assertThat(out("favicon.svg").readText()).isEqualTo(IconFixtures.SVG)
        assertThat(out("manifest.webmanifest").readText()).contains("Sample Application").contains("#2B1B7E")

        val ico = ByteBuffer.wrap(out("favicon.ico").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)

        assertThat(ico.getShort(4).toInt()).isEqualTo(IconPlan.FAVICON_SIZES.size)
    }

    @Test
    fun `desktop files are a png, an ico and an icns`() {
        task(IconPlatform.DESKTOP).generate()

        assertThat(ImageIO.read(out("icon.png")).width).isEqualTo(512)
        assertThat(ByteBuffer.wrap(out("icon.ico").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort(4).toInt())
            .isEqualTo(DesktopIconContainers.ICO_SIZES.size)
        assertThat(String(out("icon.icns").readBytes(), 0, 4, Charsets.US_ASCII)).isEqualTo("icns")
    }

    @Test
    fun `a rerun replaces the output instead of leaving a stale file`() {
        val first = task(IconPlatform.ANDROID, monochrome = true)

        first.generate()
        out("stale.txt").writeText("old")
        assertThat(out("stale.txt")).exists()
        first.generate()

        assertThat(out("stale.txt")).doesNotExist()
    }

    @Test
    fun `an svg that carries a script is refused before anything is written`() {
        val generate = task(IconPlatform.WEB, svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>x</script></svg>")

        assertThatThrownBy { generate.generate() }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.icons.source")
        assertThat(out("favicon-32.png")).doesNotExist()
    }

    @Test
    fun `an invalid colour is refused with the property named`() {
        val generate = task(IconPlatform.WEB)

        generate.backgroundColor.set("white")
        assertThatThrownBy { generate.generate() }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusJvm.icons.backgroundColor")
    }

    @Test
    fun `a background svg becomes the adaptive background layer instead of a colour`() {
        task(IconPlatform.ANDROID, background = true).generate()

        val layer = ImageIO.read(out("mipmap-mdpi/ic_launcher_background.png"))

        assertThat(layer.width).isEqualTo(108)
        assertThat(layer.getRGB(0, 0)).isEqualTo(0xFF00AA00.toInt())
        assertThat(out("mipmap-anydpi-v26/ic_launcher.xml").readText()).contains("@mipmap/ic_launcher_background")
        assertThat(out("values/ic_launcher_background.xml")).doesNotExist()
    }

    @Test
    fun `a background svg also fills behind the flattened web icons`() {
        task(IconPlatform.WEB, background = true).generate()

        assertThat(ImageIO.read(out("icon-maskable-512.png")).getRGB(0, 0)).isEqualTo(0xFF00AA00.toInt())
    }

    @Test
    fun `a background svg with a script is refused with its own property named`() {
        val generate = task(IconPlatform.ANDROID, background = true)

        File(tempDir, "bg.svg").writeText("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>x</script></svg>")
        assertThatThrownBy { generate.generate() }.hasMessageContaining("ultimaNexusJvm.icons.backgroundSource")
    }

    @Test
    fun `the web manifest carries the full name and the explicit short name`() {
        task(IconPlatform.WEB, shortName = "SA").generate()

        assertThat(out("manifest.webmanifest").readText())
            .contains("\"name\": \"Sample Application\"").contains("\"short_name\": \"SA\"")
    }

    @Test
    fun `a long name without a short name has no short name instead of a truncated one`() {
        task(IconPlatform.WEB).generate()

        assertThat(out("manifest.webmanifest").readText()).doesNotContain("short_name")
    }
}
