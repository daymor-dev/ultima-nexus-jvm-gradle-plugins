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

import groovy.json.JsonSlurper
import java.io.InputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Maven coordinates read from the repository layout path of a published file. */
data class MavenCoordinates(val group: String, val artifact: String, val version: String) {
    val key: String get() = "$group:$artifact:$version"
}

/** A dependency of a component; the [version] is null when the metadata does not state one. */
data class DependencyRef(val group: String, val artifact: String, val version: String?)

/**
 * Reads what the bundle planner needs from published metadata: the coordinates a file belongs to and the
 * coordinates a component depends on, from its POM and from its Gradle module metadata (`.module`), which also
 * names the platform artifacts a multiplatform root component is made of.
 */
object CentralBundleMetadata {

    /** Coordinates of a file at [path] (`group/as/dirs/artifact/version/file`), or null when the path is too short. */
    fun coordinates(path: String): MavenCoordinates? {
        val parts = path.split('/').filter { it.isNotEmpty() }
        if (parts.size < MIN_PATH_PARTS) return null
        val version = parts[parts.size - 2]
        val artifact = parts[parts.size - 3]
        val group = parts.subList(0, parts.size - 3).joinToString(".")
        return MavenCoordinates(group, artifact, version)
    }

    /** Dependencies and parent of a POM. */
    fun pomDependencies(pom: InputStream): Set<DependencyRef> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        val root = factory.newDocumentBuilder().parse(pom).documentElement
        val result = LinkedHashSet<DependencyRef>()
        children(root, "parent").forEach { coordinate(it)?.let(result::add) }
        children(root, "dependencies").flatMap { children(it, "dependency") }.forEach {
            coordinate(it)?.let(result::add)
        }
        return result
    }

    /** Dependencies and `available-at` redirections of a Gradle module metadata file. */
    fun moduleDependencies(module: InputStream): Set<DependencyRef> {
        val json = JsonSlurper().parse(module.reader(Charsets.UTF_8)) as? Map<*, *> ?: return emptySet()
        val result = LinkedHashSet<DependencyRef>()
        for (variant in json["variants"] as? List<*> ?: emptyList<Any>()) {
            val map = variant as? Map<*, *> ?: continue
            val availableAt = map["available-at"] as? Map<*, *>
            if (availableAt != null) {
                addCoordinates(result, availableAt, availableAt["version"])
            }
            for (dependency in map["dependencies"] as? List<*> ?: emptyList<Any>()) {
                val entry = dependency as? Map<*, *> ?: continue
                val required = (entry["version"] as? Map<*, *>)?.get("requires")
                addCoordinates(result, entry, required)
            }
        }
        return result
    }

    private fun addCoordinates(
        into: MutableSet<DependencyRef>,
        entry: Map<*, *>,
        version: Any?
    ) {
        val group = entry["group"] as? String ?: return
        val artifact = entry["module"] as? String ?: return
        into.add(DependencyRef(group, artifact, version as? String))
    }

    private fun children(parent: Element, name: String): List<Element> {
        val list = parent.childNodes
        return (0 until list.length).mapNotNull { list.item(it) as? Element }.filter { it.tagName == name }
    }

    private fun text(parent: Element, name: String): String? =
        children(parent, name).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun coordinate(element: Element): DependencyRef? {
        val group = text(element, "groupId") ?: return null
        val artifact = text(element, "artifactId") ?: return null
        return DependencyRef(group, artifact, text(element, "version"))
    }

    private const val MIN_PATH_PARTS = 4
}
