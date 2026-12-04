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

import org.junit.jupiter.api.Test
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

/**
 * Unit tests for the Android application-identity rule.
 */
class AndroidApplicationIdentityTest {

    private companion object {

        /** The identity an application is installed under. */
        private const val APPLICATION_ID = "com.example.app"

        /** A namespace deliberately different from the application id. */
        private const val NAMESPACE = "com.example.app.android"

        /** The project group, the fallback identity. */
        private const val GROUP = "dev.daymor.fallback"
    }

    @Test
    fun shouldKeepTheApplicationIdWhenANamespaceIsDeclaredToo() {
        val names = AndroidApplicationIdentity.resolve(APPLICATION_ID, GROUP, NAMESPACE)

        assertThat(names.applicationId).isEqualTo(APPLICATION_ID)
        assertThat(names.namespace).isEqualTo(NAMESPACE)
    }

    @Test
    fun shouldReuseTheApplicationIdAsTheNamespaceWhenNoneIsDeclared() {
        val names = AndroidApplicationIdentity.resolve(APPLICATION_ID, GROUP)

        assertThat(names.namespace).isEqualTo(APPLICATION_ID)
    }

    @Test
    fun shouldFallBackToTheProjectGroupWhenNoApplicationIdIsDeclared() {
        val names = AndroidApplicationIdentity.resolve(null, GROUP)

        assertThat(names.applicationId).isEqualTo(GROUP)
        assertThat(names.namespace).isEqualTo(GROUP)
    }

    @Test
    fun shouldTreatABlankApplicationIdAsAbsent() {
        val names = AndroidApplicationIdentity.resolve("  ", GROUP)

        assertThat(names.applicationId).isEqualTo(GROUP)
    }

    @Test
    fun shouldTreatABlankNamespaceAsAbsent() {
        val names = AndroidApplicationIdentity.resolve(APPLICATION_ID, GROUP, " ")

        assertThat(names.namespace).isEqualTo(APPLICATION_ID)
    }

    @Test
    fun shouldRefuseToResolveWhenNeitherAnIdNorAGroupIsPresent() {
        assertThatThrownBy { AndroidApplicationIdentity.resolve(null, "") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("needs an application id")
    }
}
