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

/** One component of a Maven Central upload: its [key] (`group:artifact:version`), the keys it needs and its size. */
data class BundleUnit(val key: String, val dependencies: Set<String>, val bytes: Long)

/** Thrown when the publications cannot be split into bundles of the requested size. */
class BundlePlanException(message: String) : IllegalStateException(message)

/**
 * Splits the components of a Maven Central upload into bundles that each stay within a size limit.
 *
 * The Central Portal accepts one archive of at most 1 GB per upload. The plan puts every component into the same
 * bundle as, or a later bundle than, the components it depends on, so uploading and publishing the bundles in
 * order never leaves a published component whose dependency is not yet published. The order is deterministic:
 * a depth-first walk over the keys in sorted order lists dependencies before dependents, and bundles are filled
 * in that order, a new one starting when the next component would exceed the limit. Components that depend on
 * each other in a cycle cannot be ordered and form one inseparable group.
 */
object CentralBundlePlanner {

    /** The Central Portal limit for one bundle, in bytes (1 GB, decimal as the Portal states it). */
    const val CENTRAL_LIMIT_BYTES: Long = 1_000_000_000L

    const val BYTES_PER_MEGABYTE: Long = 1_000_000L

    const val DEFAULT_MAX_MEGABYTES: Int = 900

    /**
     * Returns the bundles, each a list of the units it holds, in upload order.
     *
     * @throws BundlePlanException when [maxBytes] is not within the Central limit or a group of units that cannot
     *   be separated is larger than [maxBytes]
     */
    fun plan(units: Collection<BundleUnit>, maxBytes: Long): List<List<BundleUnit>> {
        if (maxBytes <= 0 || maxBytes > CENTRAL_LIMIT_BYTES) {
            throw BundlePlanException(
                "The bundle size limit must be between 1 and ${CENTRAL_LIMIT_BYTES / BYTES_PER_MEGABYTE} " +
                    "megabytes (Maven Central accepts at most 1 GB per bundle), not ${maxBytes / BYTES_PER_MEGABYTE}."
            )
        }
        val byKey = units.associateBy { it.key }
        require(byKey.size == units.size) { "Duplicate component keys in the bundle plan." }
        val groups = dependencyOrderedGroups(byKey)
        val bundles = mutableListOf<MutableList<BundleUnit>>()
        var current = 0L
        for (group in groups) {
            val size = group.sumOf { it.bytes }
            if (size > maxBytes) {
                throw BundlePlanException(
                    "Cannot fit ${group.joinToString { it.key }} into one bundle: ${megabytes(size)} MB exceed the " +
                        "limit of ${megabytes(maxBytes)} MB. Maven Central accepts at most 1 GB per bundle; " +
                        "raise the limit up to 1000 MB (property centralBundleMaxMegabytes) or shrink the component."
                )
            }
            if (bundles.isEmpty() || current + size > maxBytes) {
                bundles.add(mutableListOf())
                current = 0L
            }
            bundles.last().addAll(group)
            current += size
        }
        return bundles
    }

    private fun megabytes(bytes: Long): String = "%.1f".format(java.util.Locale.ROOT, bytes.toDouble() / BYTES_PER_MEGABYTE)

    /**
     * Tarjan's algorithm over the sorted keys: strongly connected components come out dependencies first, in a
     * deterministic order. Dependencies on keys that are not part of the upload are ignored.
     */
    private fun dependencyOrderedGroups(byKey: Map<String, BundleUnit>): List<List<BundleUnit>> {
        val index = HashMap<String, Int>()
        val low = HashMap<String, Int>()
        val onStack = HashSet<String>()
        val stack = ArrayDeque<String>()
        val groups = mutableListOf<List<BundleUnit>>()
        var counter = 0

        fun visit(key: String) {
            index[key] = counter
            low[key] = counter
            counter++
            stack.addLast(key)
            onStack.add(key)
            for (dependency in byKey.getValue(key).dependencies.filter { it in byKey && it != key }.sorted()) {
                if (dependency !in index) {
                    visit(dependency)
                    low[key] = minOf(low.getValue(key), low.getValue(dependency))
                } else if (dependency in onStack) {
                    low[key] = minOf(low.getValue(key), index.getValue(dependency))
                }
            }
            if (low.getValue(key) == index.getValue(key)) {
                val members = mutableListOf<BundleUnit>()
                while (true) {
                    val member = stack.removeLast()
                    onStack.remove(member)
                    members.add(byKey.getValue(member))
                    if (member == key) break
                }
                groups.add(members.sortedBy { it.key })
            }
        }

        for (key in byKey.keys.sorted()) {
            if (key !in index) visit(key)
        }
        return groups
    }
}
