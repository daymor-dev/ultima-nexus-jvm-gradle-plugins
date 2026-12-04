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

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writers for the two desktop icon containers, so the desktop icons come from the same SVG with no native tool.
 *
 * Both containers carry PNG payloads, which every supported OS reads: the Windows `.ico` since Vista, the macOS
 * `.icns` since 10.7. Only the container is written here; the pixels come from the rasteriser.
 */
object DesktopIconContainers {

    /** The sizes written into the `.ico`; 256 is the largest an ICO directory entry can describe. */
    val ICO_SIZES: List<Int> = listOf(16, 32, 48, 64, 128, 256)

    /**
     * The `.icns` chunks: type code and edge length in pixels, PNG-encoded (`ic07` 128, `ic08` 256, `ic09` 512,
     * `ic10` 1024 are the modern PNG types).
     */
    val ICNS_CHUNKS: List<Pair<String, Int>> = listOf("ic07" to 128, "ic08" to 256, "ic09" to 512, "ic10" to 1024)

    private const val ICO_HEADER_BYTES = 6
    private const val ICO_ENTRY_BYTES = 16
    private const val ICO_TYPE_ICON = 1
    private const val ICO_MAX_EDGE = 256
    private const val BITS_PER_PIXEL = 32
    private const val ICNS_HEADER_BYTES = 8

    /**
     * Builds an ICO file.
     *
     * @param pngBySize PNG bytes keyed by edge length in pixels (square images, 1 to 256).
     * @return the file content.
     * @throws IllegalArgumentException for no image or an edge outside 1..256.
     */
    fun ico(pngBySize: Map<Int, ByteArray>): ByteArray {

        require(pngBySize.isNotEmpty()) { "An ICO needs at least one image." }
        require(pngBySize.keys.all { it in 1..ICO_MAX_EDGE }) { "ICO images must be between 1 and $ICO_MAX_EDGE pixels." }

        val sorted = pngBySize.toSortedMap()
        val buffer = ByteBuffer.allocate(
            ICO_HEADER_BYTES + ICO_ENTRY_BYTES * sorted.size + sorted.values.sumOf { it.size },
        ).order(ByteOrder.LITTLE_ENDIAN)

        buffer.putShort(0).putShort(ICO_TYPE_ICON.toShort()).putShort(sorted.size.toShort())

        var offset = ICO_HEADER_BYTES + ICO_ENTRY_BYTES * sorted.size

        sorted.forEach { (edge, png) ->
            val encodedEdge = (if (edge == ICO_MAX_EDGE) 0 else edge).toByte()
            buffer.put(encodedEdge).put(encodedEdge).put(0).put(0)
                .putShort(1).putShort(BITS_PER_PIXEL.toShort())
                .putInt(png.size).putInt(offset)
            offset += png.size
        }
        sorted.values.forEach { buffer.put(it) }
        return buffer.array()
    }

    /**
     * Builds an ICNS file.
     *
     * @param chunks type code (four ASCII characters) to PNG bytes, in the order to write them.
     * @return the file content.
     * @throws IllegalArgumentException for no chunk or a type code that is not four characters.
     */
    fun icns(chunks: List<Pair<String, ByteArray>>): ByteArray {

        require(chunks.isNotEmpty()) { "An ICNS needs at least one image." }
        require(chunks.all { it.first.length == 4 }) { "ICNS type codes are four characters." }

        val total = ICNS_HEADER_BYTES + chunks.sumOf { ICNS_HEADER_BYTES + it.second.size }
        val out = ByteArrayOutputStream(total)

        out.write("icns".toByteArray(Charsets.US_ASCII))
        out.write(bigEndian(total))
        chunks.forEach { (type, png) ->
            out.write(type.toByteArray(Charsets.US_ASCII))
            out.write(bigEndian(ICNS_HEADER_BYTES + png.size))
            out.write(png)
        }
        return out.toByteArray()
    }

    private fun bigEndian(value: Int): ByteArray =
        ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.BIG_ENDIAN).putInt(value).array()
}
