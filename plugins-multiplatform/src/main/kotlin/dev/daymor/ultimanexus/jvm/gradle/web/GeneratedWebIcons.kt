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

package dev.daymor.ultimanexus.jvm.gradle.web

/**
 * The page-head references to the icon files the icon task writes, so the generated page links to exactly the files the
 * generator produces and the two cannot drift apart. They match the web plan in `IconPlan`.
 */
object GeneratedWebIcons {

    /** The `ultimaNexusJvm.web.icon` value: the scalable favicon and the 32 pixel raster. */
    const val ICON_LINKS: String = "favicon.svg,favicon-32.png|32x32"

    /** The web manifest the icon task writes. */
    const val MANIFEST: String = "manifest.webmanifest"

    /** The touch icon, flattened onto the background colour. */
    const val APPLE_TOUCH_ICON: String = "apple-touch-icon.png"
}
