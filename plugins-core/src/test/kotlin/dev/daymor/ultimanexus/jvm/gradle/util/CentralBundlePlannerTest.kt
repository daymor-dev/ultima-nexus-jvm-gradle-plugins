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
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class CentralBundlePlannerTest {

    private fun unit(key: String, bytes: Long, vararg dependencies: String) =
        BundleUnit(key, dependencies.toSet(), bytes)

    private fun keys(plan: List<List<BundleUnit>>) = plan.map { bundle -> bundle.map { it.key } }

    @Test
    fun `a build below the limit is one bundle`() {
        val plan = CentralBundlePlanner.plan(listOf(unit("a", 10), unit("b", 10)), 100)

        assertThat(keys(plan)).containsExactly(listOf("a", "b"))
    }

    @Test
    fun `no bundle exceeds the limit`() {
        val units = (1..9).map { unit("m$it", 40) }

        val plan = CentralBundlePlanner.plan(units, 100)

        assertThat(plan).hasSize(5)
        assertThat(plan.map { bundle -> bundle.sumOf { it.bytes } }).allMatch { it <= 100 }
        assertThat(plan.flatten()).hasSize(9)
    }

    @Test
    fun `a dependency lands in the same or an earlier bundle`() {
        val units = listOf(
            unit("app", 60, "lib"),
            unit("lib", 60, "base"),
            unit("base", 60),
            unit("other", 60, "app")
        )

        val plan = CentralBundlePlanner.plan(units, 100)

        val bundleOf = plan.withIndex().flatMap { (i, bundle) -> bundle.map { it.key to i } }.toMap()
        units.forEach { u -> u.dependencies.forEach { assertThat(bundleOf.getValue(it)).isLessThanOrEqualTo(bundleOf.getValue(u.key)) } }
        assertThat(keys(plan).flatten()).containsExactly("base", "lib", "app", "other")
    }

    @Test
    fun `the plan is deterministic whatever the input order`() {
        val units = listOf(unit("c", 30, "a"), unit("a", 30), unit("b", 30, "a", "c"), unit("d", 30))

        val first = keys(CentralBundlePlanner.plan(units, 70))
        val second = keys(CentralBundlePlanner.plan(units.reversed(), 70))

        assertThat(second).isEqualTo(first)
    }

    @Test
    fun `dependencies outside the upload are ignored`() {
        val plan = CentralBundlePlanner.plan(listOf(unit("a", 10, "external")), 100)

        assertThat(keys(plan)).containsExactly(listOf("a"))
    }

    @Test
    fun `components in a cycle stay in one bundle`() {
        val units = listOf(unit("a", 40, "b"), unit("b", 40, "a"), unit("c", 40, "a"))

        val plan = CentralBundlePlanner.plan(units, 100)

        assertThat(keys(plan)).containsExactly(listOf("a", "b"), listOf("c"))
    }

    @Test
    fun `a single component above the limit fails and names it`() {
        assertThatThrownBy { CentralBundlePlanner.plan(listOf(unit("big", 2_000_000), unit("small", 1)), 1_000_000) }
            .isInstanceOf(BundlePlanException::class.java)
            .hasMessageContaining("big")
            .hasMessageContaining("1 GB")
    }

    @Test
    fun `a limit above the Central limit is refused`() {
        assertThatThrownBy { CentralBundlePlanner.plan(listOf(unit("a", 1)), 1_001_000_000L) }
            .isInstanceOf(BundlePlanException::class.java)
            .hasMessageContaining("1000")
    }

    @Test
    fun `the default limit is below the Central limit`() {
        assertThat(CentralBundlePlanner.DEFAULT_MAX_MEGABYTES * CentralBundlePlanner.BYTES_PER_MEGABYTE)
            .isLessThan(CentralBundlePlanner.CENTRAL_LIMIT_BYTES)
    }

    @Test
    fun `an empty upload has no bundle`() {
        assertThat(CentralBundlePlanner.plan(emptyList(), 100)).isEmpty()
    }
}
