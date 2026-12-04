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
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DesktopIconContainersTest {

    private val small = byteArrayOf(1, 2, 3)
    private val large = byteArrayOf(4, 5, 6, 7, 8)

    @Test
    fun `an ico has the directory a Windows icon reader expects`() {
        val bytes = DesktopIconContainers.ico(mapOf(256 to large, 16 to small))
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        assertThat(buffer.getShort(0).toInt()).isZero()
        assertThat(buffer.getShort(2).toInt()).isEqualTo(1)
        assertThat(buffer.getShort(4).toInt()).isEqualTo(2)

        assertThat(buffer.get(6).toInt()).isEqualTo(16)
        assertThat(buffer.get(6 + 16).toInt()).isZero()
        assertThat(buffer.getInt(6 + 8)).isEqualTo(small.size)
        assertThat(buffer.getInt(6 + 16 + 8)).isEqualTo(large.size)

        val firstOffset = buffer.getInt(6 + 12)
        val secondOffset = buffer.getInt(6 + 16 + 12)

        assertThat(bytes.copyOfRange(firstOffset, firstOffset + small.size)).isEqualTo(small)
        assertThat(bytes.copyOfRange(secondOffset, secondOffset + large.size)).isEqualTo(large)
        assertThat(bytes).hasSize(6 + 2 * 16 + small.size + large.size)
    }

    @Test
    fun `an ico refuses no image and an image the format cannot describe`() {
        assertThatThrownBy { DesktopIconContainers.ico(emptyMap()) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DesktopIconContainers.ico(mapOf(257 to small)) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DesktopIconContainers.ico(mapOf(0 to small)) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `an icns is a magic, a total length and typed chunks that each include their header`() {
        val bytes = DesktopIconContainers.icns(listOf("ic07" to small, "ic08" to large))
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)

        assertThat(String(bytes, 0, 4, Charsets.US_ASCII)).isEqualTo("icns")
        assertThat(buffer.getInt(4)).isEqualTo(bytes.size)
        assertThat(bytes).hasSize(8 + (8 + small.size) + (8 + large.size))
        assertThat(String(bytes, 8, 4, Charsets.US_ASCII)).isEqualTo("ic07")
        assertThat(buffer.getInt(12)).isEqualTo(8 + small.size)
        assertThat(String(bytes, 8 + 8 + small.size, 4, Charsets.US_ASCII)).isEqualTo("ic08")
    }

    @Test
    fun `an icns refuses no image and a type code that is not four characters`() {
        assertThatThrownBy { DesktopIconContainers.icns(emptyList()) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { DesktopIconContainers.icns(listOf("ic7" to small)) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the sizes cover what Windows and macOS ask for`() {
        assertThat(DesktopIconContainers.ICO_SIZES).contains(16, 32, 48, 256).allMatch { it <= 256 }
        assertThat(DesktopIconContainers.ICNS_CHUNKS.map { it.second }).containsExactly(128, 256, 512, 1024)
    }
}
