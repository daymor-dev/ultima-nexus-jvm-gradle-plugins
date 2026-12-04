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

package dev.daymor.ultimanexus.jvm.gradle.icons

import java.awt.image.BufferedImage
import java.io.File
import java.net.URL
import java.net.URLClassLoader
import java.util.function.BiFunction

/**
 * Loads [BatikSvgRasteriser] together with Batik in a classloader of its own and calls it.
 *
 * Batik, Xerces-era XML parsers and their service files must not leak into the plugin's or Gradle's loader, and the
 * plugin's runtime classpath must stay free of a library only the icon task uses. The Batik jars are resolved on demand
 * into the `ultimaNexusIconRasteriser` configuration; this builds a loader over them that looks up the rasteriser
 * class child-first (it is compiled against Batik, which only the child sees) and everything else parent-first.
 *
 * @param batikClasspath the resolved Batik jars.
 */
class IsolatedSvgRasteriser(batikClasspath: Collection<File>) : AutoCloseable {

    private val loader: URLClassLoader

    private val rasteriser: BiFunction<ByteArray, Int, BufferedImage>

    init {
        require(batikClasspath.isNotEmpty()) {
            "The SVG rasteriser classpath is empty; the ultimaNexusIconRasteriser configuration resolved no jar."
        }

        if (System.getProperty(HEADLESS_PROPERTY) == null) {
            System.setProperty(HEADLESS_PROPERTY, "true")
        }

        val ownLocation = checkNotNull(IsolatedSvgRasteriser::class.java.protectionDomain.codeSource?.location) {
            "The plugin's code location is unknown."
        }
        val urls = (listOf(ownLocation) + batikClasspath.map { it.toURI().toURL() }).toTypedArray()

        loader = ChildFirstLoader(urls, IsolatedSvgRasteriser::class.java.classLoader, RASTERISER_CLASS)

        @Suppress("UNCHECKED_CAST")
        rasteriser = Class.forName(RASTERISER_CLASS, true, loader)
            .getDeclaredConstructor()
            .newInstance() as BiFunction<ByteArray, Int, BufferedImage>
    }

    /**
     * Rasterises an SVG.
     *
     * @param svg the document bytes.
     * @param pixels the edge length of the square result.
     * @return a transparent ARGB image.
     */
    fun render(svg: ByteArray, pixels: Int): BufferedImage = rasteriser.apply(svg, pixels)

    override fun close() {
        loader.close()
    }

    private class ChildFirstLoader(urls: Array<URL>, parent: ClassLoader, private val childFirst: String) :
        URLClassLoader(urls, parent) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name != childFirst && !name.startsWith("$childFirst\$")) {
                return super.loadClass(name, resolve)
            }
            synchronized(getClassLoadingLock(name)) {
                val loaded = findLoadedClass(name) ?: findClass(name)

                if (resolve) {
                    resolveClass(loaded)
                }
                return loaded
            }
        }
    }

    private companion object {

        const val HEADLESS_PROPERTY = "java.awt.headless"

        const val RASTERISER_CLASS = "dev.daymor.ultimanexus.jvm.gradle.icons.BatikSvgRasteriser"
    }
}
