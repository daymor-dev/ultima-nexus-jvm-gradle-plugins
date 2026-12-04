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

import java.awt.AlphaComposite
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** Draws a rasterised artwork onto a canvas: centring, margin, background and circular mask. Plain `java.awt`. */
object IconCompositor {

    /**
     * Composes one canvas.
     *
     * @param artwork the artwork already rasterised at `round(canvas * scale)` pixels.
     * @param canvas the edge length of the square result.
     * @param background the colour to fill with first, or `null` for a transparent canvas.
     * @param backgroundImage a rasterised background (a gradient, say) drawn over [background] across the whole canvas.
     * @param round clip everything to the circle inscribed in the canvas.
     * @return the ARGB image.
     */
    fun compose(
        artwork: BufferedImage,
        canvas: Int,
        background: Color?,
        round: Boolean,
        backgroundImage: BufferedImage? = null,
    ): BufferedImage {

        require(canvas > 0) { "The canvas must be at least one pixel." }

        val result = BufferedImage(canvas, canvas, BufferedImage.TYPE_INT_ARGB)
        val g = result.createGraphics()

        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            if (round) {
                g.color = Color.WHITE
                g.fill(Ellipse2D.Double(0.0, 0.0, canvas.toDouble(), canvas.toDouble()))
                g.composite = AlphaComposite.SrcIn
            }
            if (background != null) {
                g.color = background
                g.fillRect(0, 0, canvas, canvas)
            }
            if (backgroundImage != null) {
                g.drawImage(backgroundImage, 0, 0, canvas, canvas, null)
            }
            g.drawImage(artwork, (canvas - artwork.width) / 2, (canvas - artwork.height) / 2, null)
        } finally {
            g.dispose()
        }
        return result
    }

    /**
     * The edge length the artwork is rasterised at for a canvas and scale.
     *
     * @param canvas the canvas edge.
     * @param scale the share of the canvas the artwork covers, above 0 and at most 1.
     * @return at least one pixel.
     */
    fun artworkPixels(canvas: Int, scale: Double): Int {

        require(scale > 0.0 && scale <= 1.0) { "The artwork scale must be above 0 and at most 1, not $scale." }
        return maxOf(1, Math.round(canvas * scale).toInt())
    }

    /**
     * PNG-encodes an image.
     *
     * @param image the image.
     * @return the PNG bytes.
     */
    fun png(image: BufferedImage): ByteArray {

        val out = ByteArrayOutputStream()

        check(ImageIO.write(image, "png", out)) { "No PNG writer is available in this JVM." }
        return out.toByteArray()
    }
}
