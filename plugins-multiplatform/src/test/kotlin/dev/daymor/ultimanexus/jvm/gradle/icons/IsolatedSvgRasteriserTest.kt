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
import org.junit.jupiter.api.Test
import java.io.File

/** The fixture SVG and the classpath the tests hand the rasteriser: everything the test JVM itself runs on. */
internal object IconFixtures {

    /** A violet tile with a white disc: opaque corners, white centre. */
    const val SVG: String =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">""" +
            """<rect width="100" height="100" fill="#2B1B7E"/><circle cx="50" cy="50" r="30" fill="#FFFFFF"/></svg>"""

    /** A flat green background, standing in for a gradient. */
    const val BACKGROUND_SVG: String =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">""" +
            """<rect width="100" height="100" fill="#00AA00"/></svg>"""

    /** A one-colour mark with a transparent background, for the themed layer. */
    const val MONOCHROME_SVG: String =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100">""" +
            """<circle cx="50" cy="50" r="30" fill="#000000"/></svg>"""

    fun classpath(): List<File> =
        System.getProperty("java.class.path").split(File.pathSeparator).filter { it.isNotBlank() }.map(::File)
}

class IsolatedSvgRasteriserTest {

    @Test
    fun `an svg is rasterised at the requested size with its own colours and a transparent surround`() {
        IsolatedSvgRasteriser(IconFixtures.classpath()).use { rasteriser ->
            val image = rasteriser.render(IconFixtures.SVG.toByteArray(), 64)

            assertThat(image.width).isEqualTo(64)
            assertThat(image.height).isEqualTo(64)
            assertThat(image.getRGB(2, 2)).isEqualTo(0xFF2B1B7E.toInt())
            assertThat(image.getRGB(32, 32)).isEqualTo(0xFFFFFFFF.toInt())
        }
    }

    @Test
    fun `a drawing with no background stays transparent where nothing is drawn`() {
        IsolatedSvgRasteriser(IconFixtures.classpath()).use { rasteriser ->
            val image = rasteriser.render(IconFixtures.MONOCHROME_SVG.toByteArray(), 48)

            assertThat(image.getRGB(1, 1) ushr 24).isZero()
            assertThat(image.getRGB(24, 24) ushr 24).isEqualTo(255)
        }
    }

    @Test
    fun `the rasteriser class lives in its own loader, not in the plugin's`() {

        IsolatedSvgRasteriser(IconFixtures.classpath()).use { rasteriser ->
            val loader = rasteriser.javaClass.getDeclaredField("rasteriser").also { it.isAccessible = true }
                .get(rasteriser).javaClass.classLoader

            assertThat(loader).isNotSameAs(IsolatedSvgRasteriser::class.java.classLoader)
        }
    }

    @Test
    fun `an empty classpath is refused with the configuration named`() {
        org.assertj.core.api.Assertions.assertThatThrownBy { IsolatedSvgRasteriser(emptyList()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("ultimaNexusIconRasteriser")
    }
}
