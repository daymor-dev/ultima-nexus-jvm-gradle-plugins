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

import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionFromProperty
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.conventionIfNotNull
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyAsBoolean
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyAsInt
import dev.daymor.ultimanexus.jvm.gradle.util.PropertyUtils.findPropertyOrNull
import org.assertj.core.api.Assertions.assertThat
import org.gradle.api.Project
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class PropertyUtilsTest {

    @TempDir
    lateinit var tempDir: File

    private fun project(vararg properties: Pair<String, Any>): Project {
        val project = ProjectBuilder.builder().withProjectDir(tempDir).build()
        properties.forEach { (key, value) -> project.extensions.extraProperties[key] = value }
        return project
    }

    @Nested
    inner class FindPropertyOrNull {

        @Test
        fun `returns null when property not set`() {
            val result = project().findPropertyOrNull("test.key")

            assertThat(result).isNull()
        }

        @Test
        fun `returns value when property is set`() {
            val result = project("test.key" to "test-value").findPropertyOrNull("test.key")

            assertThat(result).isEqualTo("test-value")
        }

        @Test
        fun `converts non-string values to string`() {
            val result = project("test.key" to 42).findPropertyOrNull("test.key")

            assertThat(result).isEqualTo("42")
        }
    }

    @Nested
    inner class FindPropertyAsBoolean {

        @Test
        fun `returns true when property is true`() {
            val result = project("test.enabled" to "true").findPropertyAsBoolean("test.enabled", false)

            assertThat(result).isTrue()
        }

        @Test
        fun `returns false when property is false`() {
            val result = project("test.enabled" to "false").findPropertyAsBoolean("test.enabled", true)

            assertThat(result).isFalse()
        }

        @Test
        fun `returns default when property not set`() {
            val result = project().findPropertyAsBoolean("test.enabled", true)

            assertThat(result).isTrue()
        }

        @Test
        fun `returns false for invalid boolean value`() {
            val result = project("test.enabled" to "invalid").findPropertyAsBoolean("test.enabled", true)

            assertThat(result).isFalse()
        }
    }

    @Nested
    inner class FindPropertyAsInt {

        @Test
        fun `returns int value when property is valid integer`() {
            val result = project("test.count" to "42").findPropertyAsInt("test.count", 0)

            assertThat(result).isEqualTo(42)
        }

        @Test
        fun `returns default when property not set`() {
            val result = project().findPropertyAsInt("test.count", 10)

            assertThat(result).isEqualTo(10)
        }

        @Test
        fun `returns default for invalid integer value`() {
            val result = project("test.count" to "not-a-number").findPropertyAsInt("test.count", 5)

            assertThat(result).isEqualTo(5)
        }

        @Test
        fun `returns default for empty value`() {
            val result = project("test.count" to "").findPropertyAsInt("test.count", 7)

            assertThat(result).isEqualTo(7)
        }
    }

    @Nested
    inner class ConventionIfNotNull {

        @Test
        fun `sets convention when value provided`() {
            val property = project().objects.property(String::class.java)

            property.conventionIfNotNull("test-value")

            assertThat(property.orNull).isEqualTo("test-value")
        }

        @Test
        fun `skips convention when value is null`() {
            val property = project().objects.property(String::class.java)

            property.conventionIfNotNull(null)

            assertThat(property.isPresent).isFalse()
        }
    }

    @Nested
    inner class StringConventionFromProperty {

        @Test
        fun `sets convention when property exists`() {
            val project = project("test.key" to "value-from-property")
            val property = project.objects.property(String::class.java)

            property.conventionFromProperty(project, "test.key")

            assertThat(property.orNull).isEqualTo("value-from-property")
        }

        @Test
        fun `skips convention when property not set`() {
            val project = project()
            val property = project.objects.property(String::class.java)

            property.conventionFromProperty(project, "test.key")

            assertThat(property.isPresent).isFalse()
        }

        @Test
        fun `keeps an explicitly set value over the convention`() {
            val project = project("test.key" to "value-from-property")
            val property = project.objects.property(String::class.java)
            property.set("explicit")

            property.conventionFromProperty(project, "test.key")

            assertThat(property.get()).isEqualTo("explicit")
        }
    }

    @Nested
    inner class BooleanConventionFromProperty {

        @Test
        fun `sets convention to true from property`() {
            val project = project("test.enabled" to "true")
            val property = project.objects.property(Boolean::class.javaObjectType)

            property.conventionFromProperty(project, "test.enabled", false)

            assertThat(property.get()).isTrue()
        }

        @Test
        fun `sets convention to default when property not set`() {
            val project = project()
            val property = project.objects.property(Boolean::class.javaObjectType)

            property.conventionFromProperty(project, "test.enabled", true)

            assertThat(property.get()).isTrue()
        }
    }

    @Nested
    inner class IntConventionFromProperty {

        @Test
        fun `sets convention from property value`() {
            val project = project("test.count" to "99")
            val property = project.objects.property(Int::class.javaObjectType)

            property.conventionFromProperty(project, "test.count", 0)

            assertThat(property.get()).isEqualTo(99)
        }

        @Test
        fun `sets convention to default when property not set`() {
            val project = project()
            val property = project.objects.property(Int::class.javaObjectType)

            property.conventionFromProperty(project, "test.count", 25)

            assertThat(property.get()).isEqualTo(25)
        }
    }
}
