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

package dev.daymor.ultimanexus.jvm.gradle

import dev.daymor.ultimanexus.jvm.gradle.test.GradleProjectFixture
import dev.daymor.ultimanexus.jvm.gradle.test.taskSucceeded
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * Guards the PMD type inference defect documented in `check-plugins.adoc` ("Known issue: ConcurrentModificationException
 * in type inference"): PMD 7.19.0 through 7.28.0 throw while inferring the type arguments of a generic call whose type
 * parameters are `I extends Comparable<? super I> & Serializable, M extends List<I>` and whose `M` is only fixed by the
 * argument. The first test fails the day a PMD release stops throwing, which is the signal to delete this class, the
 * documented known issue and the explicit type arguments in the consumers' tests. The second test proves the
 * explicit-type-argument form, which the consumers use instead, stays analysable.
 * Resolving the PMD classpath needs Maven Central or a warm Gradle cache.
 */
class PmdInferenceDefectGuardTest {

    @TempDir
    lateinit var tempDir: File

    private val pmdPlugin = "dev.daymor.ultimanexus.jvm.gradle.check.pmd"

    private fun project(body: String): GradleProjectFixture =
        GradleProjectFixture(tempDir)
            .withSettings("rootProject.name = \"fixture\"")
            .withProperties("check.allowGenericDefaults" to "true")
            .withBuildScript(
                """
                plugins {
                    java
                    id("$pmdPlugin")
                }
                repositories { mavenCentral() }
                pmdConfig { ruleSetFile = "config/pmd/ruleset.xml" }
                // The guard looks for processing errors, not for rule violations of the fixture source.
                tasks.withType<Pmd> { ignoreFailures = true }
                """.trimIndent()
            )
            .withSourceFile(
                "config/pmd/ruleset.xml",
                """
                <?xml version="1.0"?>
                <ruleset name="fixture" xmlns="http://pmd.sourceforge.net/ruleset/2.0.0">
                  <description>Fixture ruleset</description>
                  <rule ref="category/java/bestpractices.xml/UnusedLocalVariable"/>
                </ruleset>
                """.trimIndent()
            )
            .withSourceFile(
                "src/main/java/example/Names.java",
                """
                package example;

                import java.io.Serializable;
                import java.util.ArrayList;
                import java.util.List;

                public final class Names extends ArrayList<String> {

                    public static <I extends Comparable<? super I> & Serializable, M extends List<I>> M find(Class<M> type) {
                        return null;
                    }

                    public static Names lookup() {
                        $body
                    }
                }
                """.trimIndent()
            )

    /** Gradle's PMD task does not fail on a processing error; the XML report carries it as an `error` element. */
    private val report get() = File(tempDir, "build/reports/pmd/main.xml").readText()

    @Test
    fun `PMD still throws while inferring the F-bounded generic call (delete this guard when it stops)`() {
        val result = project("return find(Names.class);").build("pmdMain")

        assertThat(result.taskSucceeded(":pmdMain")).isTrue()
        assertThat(report).contains("<error", "ConcurrentModificationException")
    }

    @Test
    fun `explicit type arguments keep the same call analysable`() {
        val result = project("return Names.<String, Names>find(Names.class);").build("pmdMain")

        assertThat(result.taskSucceeded(":pmdMain")).isTrue()
        assertThat(report).doesNotContain("<error")
    }
}
