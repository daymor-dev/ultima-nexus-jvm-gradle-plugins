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

package dev.daymor.ultimanexus.jvm.gradle.android

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.InvalidUserDataException
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * Unit tests for reading an Android API level from a property: "37" and "37.1" are levels, anything else is named.
 */
class AndroidApiLevelTest {

    @Test
    fun shouldReadAMajorLevelWithNoMinorRelease() {
        assertThat(AndroidApiLevel.parse("37", PROPERTY)).isEqualTo(AndroidApiLevel(37, 0))
    }

    @Test
    fun shouldReadAMajorLevelWithItsMinorRelease() {
        assertThat(AndroidApiLevel.parse("37.1", PROPERTY)).isEqualTo(AndroidApiLevel(37, 1))
    }

    @Test
    fun shouldIgnoreSurroundingWhitespace() {
        assertThat(AndroidApiLevel.parse(" 36.2 ", PROPERTY)).isEqualTo(AndroidApiLevel(36, 2))
    }

    @Test
    fun shouldWriteALevelTheWayTheSdkNamesIt() {
        assertThat(AndroidApiLevel(37).toString()).isEqualTo("37")
        assertThat(AndroidApiLevel(37, 1).toString()).isEqualTo("37.1")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "abc", "37.", ".1", "37.1.2", "37,1", "-37", "0", "0.1", "37.x", "1000"])
    fun shouldRejectAValueThatIsNotALevelAndNameTheProperty(value: String) {
        assertThatThrownBy { AndroidApiLevel.parse(value, PROPERTY) }
            .isInstanceOf(InvalidUserDataException::class.java)
            .hasMessageContaining(PROPERTY)
    }

    private companion object {

        const val PROPERTY = "ultimaNexusJvm.android.compileSdk"
    }
}
