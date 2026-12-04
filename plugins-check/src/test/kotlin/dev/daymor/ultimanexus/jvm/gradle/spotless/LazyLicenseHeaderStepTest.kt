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

package dev.daymor.ultimanexus.jvm.gradle.spotless

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class LazyLicenseHeaderStepTest {

    @TempDir
    lateinit var tempDir: File

    private val header = "/*\n * Copyright (C) 2025 Acme.\n */"

    @Test
    fun `does not read the header while the step is created`() {
        val reads = AtomicInteger()

        LazyLicenseHeaderStep.create("(package |@file|import )") {
            reads.incrementAndGet()
            header
        }

        assertThat(reads).hasValue(0)
    }

    @Test
    fun `prefixes a file without a header when it formats`() {
        val step = LazyLicenseHeaderStep.create("(package |@file|import )") { header }

        val formatted = step.format("package demo\n\nclass A\n", File(tempDir, "A.kt"))

        assertThat(formatted).isEqualTo("$header\npackage demo\n\nclass A\n")
    }

    @Test
    fun `reads the header once however many files it formats`() {
        val reads = AtomicInteger()
        val step = LazyLicenseHeaderStep.create("(package |@file|import )") {
            reads.incrementAndGet()
            header
        }

        step.format("package demo\n", File(tempDir, "A.kt"))
        step.format("package demo\n", File(tempDir, "B.kt"))

        assertThat(reads).hasValue(1)
    }
}
