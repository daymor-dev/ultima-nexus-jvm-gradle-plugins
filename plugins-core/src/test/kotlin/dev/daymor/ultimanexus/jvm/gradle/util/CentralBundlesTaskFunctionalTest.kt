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

package dev.daymor.ultimanexus.jvm.gradle.util

import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** TestKit run of [CentralBundlesTask] over a synthetic multi-module repository with a one-megabyte limit. */
class CentralBundlesTaskFunctionalTest {

    @TempDir
    lateinit var tempDir: File

    private val group = "dev/example/lib"

    @BeforeEach
    fun project() {
        GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"bundles\"")
            .withBuildScript(
                """
                plugins {
                    id("dev.daymor.ultimanexus.jvm.gradle.feature.central-bundles")
                }

                tasks.named<dev.daymor.ultimanexus.jvm.gradle.util.CentralBundlesTask>("centralBundles") {
                    publications.from(fileTree("repo"))
                    maxMegabytes = 1
                    outputDirectory = layout.buildDirectory.dir("out")
                }
                """.trimIndent()
            )
    }

    private fun publish(artifact: String, version: String = "1.0", signed: Boolean = true, jarBytes: Int = 600_000, dependsOn: List<String> = emptyList()) {
        val dir = File(tempDir, "repo/$group/$artifact/$version").apply { mkdirs() }
        val dependencies = dependsOn.joinToString("") {
            "<dependency><groupId>dev.example.lib</groupId><artifactId>$it</artifactId><version>$version</version></dependency>"
        }
        val files = mapOf(
            "$artifact-$version.pom" to
                ("<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><dependencies>$dependencies</dependencies></project>")
                    .toByteArray(),
            "$artifact-$version.jar" to ByteArray(jarBytes) { (it * 31 + artifact.hashCode()).toByte() }
        )
        files.forEach { (name, bytes) ->
            File(dir, name).writeBytes(bytes)
            File(dir, "$name.md5").writeText("md5")
            File(dir, "$name.sha1").writeText("sha1")
            if (signed) File(dir, "$name.asc").writeText("sig")
        }
        File(dir.parentFile, "maven-metadata.xml").writeText("<metadata/>")
    }

    private fun out() = File(tempDir, "build/out")

    private fun entries(zip: File): Set<String> = ZipFile(zip).use { z -> z.entries().asSequence().map { it.name }.toSet() }

    private fun fixture() = GradleProjectFixture(tempDir)

    @Test
    fun `bundles stay under the limit and dependencies come first`() {
        publish("app", dependsOn = listOf("lib"))
        publish("lib", dependsOn = listOf("base"))
        publish("base")

        fixture().build("centralBundles")

        val manifest = File(out(), "central-bundles.txt").readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        assertThat(manifest.map { it[0] }).containsExactly(
            "central-bundle-1-of-3.zip", "central-bundle-2-of-3.zip", "central-bundle-3-of-3.zip"
        )
        manifest.forEach { (name, components, bytes, sha) ->
            val zip = File(out(), name)
            assertThat(components).isEqualTo("1")
            assertThat(zip.length()).isEqualTo(bytes.toLong()).isLessThan(1_000_000L)
            assertThat(MessageDigest.getInstance("SHA-256").digest(zip.readBytes()).joinToString("") { "%02x".format(it) })
                .isEqualTo(sha)
        }
        assertThat(entries(File(out(), "central-bundle-1-of-3.zip"))).contains("$group/base/1.0/base-1.0.jar", "$group/base/1.0/base-1.0.jar.asc", "$group/base/1.0/base-1.0.pom.sha1")
        assertThat(entries(File(out(), "central-bundle-2-of-3.zip"))).contains("$group/lib/1.0/lib-1.0.pom")
        assertThat(entries(File(out(), "central-bundle-3-of-3.zip"))).contains("$group/app/1.0/app-1.0.pom")
        assertThat(entries(File(out(), "central-bundle-1-of-3.zip"))).noneMatch { it.contains("maven-metadata") }
        assertThat(File(out(), "upload-central-bundles.sh")).isExecutable()
        assertThat(File(out(), "upload-central-bundles.sh").readText()).contains("VALIDATED")
    }

    @Test
    fun `a small build is one complete bundle`() {
        publish("one", jarBytes = 100)
        publish("two", jarBytes = 100)

        fixture().build("centralBundles")

        assertThat(out().list()).contains("central-bundle-1-of-1.zip")
        assertThat(entries(File(out(), "central-bundle-1-of-1.zip"))).contains(
            "$group/one/1.0/one-1.0.jar", "$group/two/1.0/two-1.0.jar.asc"
        )
    }

    @Test
    fun `the same input gives the same bundles`() {
        publish("app", dependsOn = listOf("lib"))
        publish("lib")
        fixture().build("centralBundles")
        val first = File(out(), "central-bundles.txt").readText()

        File(tempDir, "build").deleteRecursively()
        fixture().build("centralBundles")

        assertThat(File(out(), "central-bundles.txt").readText()).isEqualTo(first)
    }

    @Test
    fun `unsigned files are refused`() {
        publish("lib", signed = false)

        val result = fixture().buildAndFail("centralBundles")

        assertThat(result.output).contains("Refusing to bundle unsigned files")
    }

    @Test
    fun `a snapshot version is refused`() {
        publish("lib", version = "1.0-SNAPSHOT")

        val result = fixture().buildAndFail("centralBundles")

        assertThat(result.output).contains("SNAPSHOT")
    }

    @Test
    fun `a single component above the limit fails with a clear message`() {
        publish("huge", jarBytes = 1_500_000)

        val result = fixture().buildAndFail("centralBundles")

        assertThat(result.output).contains("dev.example.lib:huge:1.0").contains("exceed the limit")
    }

    @Test
    fun `an empty staging directory fails`() {
        File(tempDir, "repo").mkdirs()

        val result = fixture().buildAndFail("centralBundles")

        assertThat(result.output).contains("Nothing was staged")
    }
}
