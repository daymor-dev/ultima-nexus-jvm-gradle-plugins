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
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

class IconCompositorTest {

    private fun solid(edge: Int, argb: Int): BufferedImage =
        BufferedImage(edge, edge, BufferedImage.TYPE_INT_ARGB).also { image ->
            for (x in 0 until edge) for (y in 0 until edge) image.setRGB(x, y, argb)
        }

    @Test
    fun `artwork is centred on the canvas with the margin the scale leaves`() {
        val art = solid(edge = 8, argb = 0xFFFF0000.toInt())
        val result = IconCompositor.compose(art, canvas = 16, background = null, round = false)

        assertThat(result.width).isEqualTo(16)
        assertThat(result.getRGB(0, 0) ushr 24).`as`("the margin stays transparent").isZero()
        assertThat(result.getRGB(8, 8)).isEqualTo(0xFFFF0000.toInt())
        assertThat(result.getRGB(4, 4)).isEqualTo(0xFFFF0000.toInt())
        assertThat(result.getRGB(3, 3) ushr 24).isZero()
    }

    @Test
    fun `a background fills the margin`() {
        val result = IconCompositor.compose(solid(8, 0xFFFF0000.toInt()), 16, Color(0x00FF00), round = false)

        assertThat(result.getRGB(0, 0)).isEqualTo(0xFF00FF00.toInt())
    }

    @Test
    fun `a background image fills the whole canvas under the artwork`() {
        val gradient = solid(16, 0xFF00FF00.toInt())
        val result = IconCompositor.compose(solid(8, 0xFFFF0000.toInt()), 16, null, round = false, backgroundImage = gradient)

        assertThat(result.getRGB(0, 0)).isEqualTo(0xFF00FF00.toInt())
        assertThat(result.getRGB(8, 8)).isEqualTo(0xFFFF0000.toInt())
    }

    @Test
    fun `a round icon is transparent in the corners and opaque in the middle`() {
        val result = IconCompositor.compose(solid(32, 0xFF0000FF.toInt()), 32, null, round = true)

        assertThat(result.getRGB(0, 0) ushr 24).isZero()
        assertThat(result.getRGB(31, 31) ushr 24).isZero()
        assertThat(result.getRGB(16, 16)).isEqualTo(0xFF0000FF.toInt())
    }

    @Test
    fun `the artwork size follows the scale and is never below one pixel`() {
        assertThat(IconCompositor.artworkPixels(512, 0.8)).isEqualTo(410)
        assertThat(IconCompositor.artworkPixels(48, 1.0)).isEqualTo(48)
        assertThat(IconCompositor.artworkPixels(1, 0.1)).isEqualTo(1)
        assertThatThrownBy { IconCompositor.artworkPixels(48, 0.0) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { IconCompositor.artworkPixels(48, 1.5) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the png bytes decode back to the same size`() {
        val bytes = IconCompositor.png(solid(5, 0xFF123456.toInt()))
        val decoded = ImageIO.read(bytes.inputStream())

        assertThat(bytes.take(PNG_SIGNATURE.size)).containsExactly(*PNG_SIGNATURE.toTypedArray())
        assertThat(decoded.width).isEqualTo(5)
        assertThat(decoded.getRGB(2, 2)).isEqualTo(0xFF123456.toInt())
    }

    private companion object {

        val PNG_SIGNATURE: List<Byte> = listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).map { it.toByte() }
    }
}
