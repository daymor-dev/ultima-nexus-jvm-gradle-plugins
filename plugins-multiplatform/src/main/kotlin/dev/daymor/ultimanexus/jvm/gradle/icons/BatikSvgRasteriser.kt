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

import org.apache.batik.transcoder.TranscoderInput
import org.apache.batik.transcoder.TranscoderOutput
import org.apache.batik.transcoder.image.ImageTranscoder
import org.apache.batik.transcoder.SVGAbstractTranscoder
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.util.function.BiFunction

/**
 * Rasterises an SVG with Apache Batik.
 *
 * This class is never loaded by the plugin's own classloader: Batik is not on the plugin's runtime classpath, and
 * [IsolatedSvgRasteriser] loads it from a private loader that sees the Batik jars the build resolved. Only JDK types
 * cross that boundary (`BiFunction`, `byte[]`, `BufferedImage`).
 *
 * Nothing is executed and nothing is fetched: scripts and external resources are switched off, which is Batik's
 * documented hardening after the external-resource advisories of 1.16 (CVE-2022-44729).
 */
class BatikSvgRasteriser : BiFunction<ByteArray, Int, BufferedImage> {

    /**
     * Renders the SVG to a transparent square.
     *
     * @param svg the document bytes.
     * @param pixels the edge length of the result.
     * @return the image.
     */
    override fun apply(svg: ByteArray, pixels: Int): BufferedImage {

        val transcoder = Capture()

        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_WIDTH, pixels.toFloat())
        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_HEIGHT, pixels.toFloat())
        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_EXECUTE_ONLOAD, false)
        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_ALLOWED_SCRIPT_TYPES, "")
        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_CONSTRAIN_SCRIPT_ORIGIN, true)
        transcoder.addTranscodingHint(SVGAbstractTranscoder.KEY_ALLOW_EXTERNAL_RESOURCES, false)
        transcoder.transcode(TranscoderInput(ByteArrayInputStream(svg)), null)

        return checkNotNull(transcoder.image) { "Batik produced no image." }
    }

    /** Keeps the bitmap instead of encoding it, so the host composes it before the single PNG encode. */
    private class Capture : ImageTranscoder() {

        var image: BufferedImage? = null

        override fun createImage(width: Int, height: Int): BufferedImage =
            BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)

        override fun writeImage(img: BufferedImage?, output: TranscoderOutput?) {
            image = img
        }
    }
}
