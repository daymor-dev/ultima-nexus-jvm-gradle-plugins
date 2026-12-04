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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CentralBundleMetadataTest {

    @Test
    fun `coordinates come from the repository layout path`() {
        val coordinates = CentralBundleMetadata.coordinates("dev/daymor/x/core/1.2.3/core-1.2.3.pom")

        assertThat(coordinates).isEqualTo(MavenCoordinates("dev.daymor.x", "core", "1.2.3"))
        assertThat(coordinates?.key).isEqualTo("dev.daymor.x:core:1.2.3")
    }

    @Test
    fun `a path that is too short has no coordinates`() {
        assertThat(CentralBundleMetadata.coordinates("a/b.txt")).isNull()
    }

    @Test
    fun `a pom yields its dependencies and parent`() {
        val pom = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <parent><groupId>g</groupId><artifactId>parent</artifactId><version>1</version></parent>
              <dependencies>
                <dependency><groupId>g</groupId><artifactId>lib</artifactId><version>1</version></dependency>
                <dependency><groupId>h</groupId><artifactId>other</artifactId></dependency>
              </dependencies>
            </project>
        """.trimIndent()

        val dependencies = CentralBundleMetadata.pomDependencies(pom.byteInputStream())

        assertThat(dependencies).containsExactlyInAnyOrder(
            DependencyRef("g", "parent", "1"),
            DependencyRef("g", "lib", "1"),
            DependencyRef("h", "other", null)
        )
    }

    @Test
    fun `a pom with a doctype is refused`() {
        val pom = "<!DOCTYPE project [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><project>&x;</project>"

        org.assertj.core.api.Assertions.assertThatThrownBy {
            CentralBundleMetadata.pomDependencies(pom.byteInputStream())
        }.isInstanceOf(Exception::class.java)
    }

    @Test
    fun `module metadata yields dependencies and platform redirections`() {
        val module = """
            {"formatVersion":"1.1","variants":[
              {"name":"a","dependencies":[{"group":"g","module":"lib","version":{"requires":"2"}}]},
              {"name":"b","available-at":{"url":"..","group":"g","module":"root-jvm","version":"2"}}
            ]}
        """.trimIndent()

        val dependencies = CentralBundleMetadata.moduleDependencies(module.byteInputStream())

        assertThat(dependencies).containsExactlyInAnyOrder(
            DependencyRef("g", "lib", "2"),
            DependencyRef("g", "root-jvm", "2")
        )
    }
}
