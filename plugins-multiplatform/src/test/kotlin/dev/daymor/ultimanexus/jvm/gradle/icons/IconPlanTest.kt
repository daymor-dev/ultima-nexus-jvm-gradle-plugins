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

import dev.daymor.ultimanexus.jvm.gradle.web.GeneratedWebIcons
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class IconPlanTest {

    @Test
    fun `android gets a legacy, a round and an adaptive foreground file per density, at the sizes the platform defines`() {
        val plan = IconPlan.of(IconPlatform.ANDROID, monochrome = false)
        val bySize = plan.pngs.associate { it.path to it.pixels }

        assertThat(bySize).containsEntry("mipmap-mdpi/ic_launcher.png", 48)
            .containsEntry("mipmap-xxxhdpi/ic_launcher.png", 192)
            .containsEntry("mipmap-hdpi/ic_launcher_round.png", 72)
            .containsEntry("mipmap-mdpi/ic_launcher_foreground.png", 108)
            .containsEntry("mipmap-xxxhdpi/ic_launcher_foreground.png", 432)
        assertThat(plan.pngs).hasSize(IconPlan.ANDROID_DENSITIES.size * 3)
        assertThat(plan.pngs.filter { it.path.endsWith("ic_launcher_round.png") }).allMatch { it.round }
        assertThat(plan.pngs.filter { it.path.endsWith("ic_launcher.png") }).noneMatch { it.round }
        assertThat(plan.pngs.filter { it.path.endsWith("_foreground.png") }).allMatch { it.layer == IconLayer.FOREGROUND }
    }

    @Test
    fun `the themed layer is planned only when a monochrome source exists`() {
        assertThat(IconPlan.of(IconPlatform.ANDROID, false).pngs).noneMatch { it.layer == IconLayer.MONOCHROME }

        val themed = IconPlan.of(IconPlatform.ANDROID, true).pngs.filter { it.layer == IconLayer.MONOCHROME }

        assertThat(themed).hasSize(IconPlan.ANDROID_DENSITIES.size)
        assertThat(themed).allMatch { it.path.endsWith("ic_launcher_monochrome.png") }
    }

    @Test
    fun `the density table follows the 48dp launcher and 108dp adaptive grids`() {
        IconPlan.ANDROID_DENSITIES.forEach { (name, legacy, adaptive) ->
            val factor = mapOf("mdpi" to 1.0, "hdpi" to 1.5, "xhdpi" to 2.0, "xxhdpi" to 3.0, "xxxhdpi" to 4.0).getValue(name)

            assertThat(legacy).isEqualTo((48 * factor).toInt())
            assertThat(adaptive).isEqualTo((108 * factor).toInt())
        }
    }

    @Test
    fun `web files are exactly the ones the generated page and manifest link to`() {
        val plan = IconPlan.of(IconPlatform.WEB, monochrome = false)
        val paths = plan.pngs.map { it.path }

        assertThat(paths).contains("favicon-32.png", "apple-touch-icon.png", "icon-192.png", "icon-512.png", "icon-maskable-512.png")
        assertThat(plan.icoPath).isEqualTo("favicon.ico")
        assertThat(GeneratedWebIcons.ICON_LINKS.split(',').map { it.substringBefore('|') })
            .allMatch { it == "favicon.svg" || it in paths }
        assertThat(GeneratedWebIcons.APPLE_TOUCH_ICON).isIn(paths)
    }

    @Test
    fun `the touch and maskable icons are flattened and the maskable one keeps the safe zone`() {
        val plan = IconPlan.of(IconPlatform.WEB, false).pngs.associateBy { it.path }

        assertThat(plan.getValue("apple-touch-icon.png").flatten).isTrue()
        assertThat(plan.getValue("icon-maskable-512.png").flatten).isTrue()
        assertThat(plan.getValue("icon-maskable-512.png").scale).isEqualTo(IconPlan.MASKABLE_SCALE)
        assertThat(plan.getValue("icon-512.png").flatten).isFalse()
    }

    @Test
    fun `desktop gets the three installer formats under the names the Compose plugin wiring reads`() {
        val plan = IconPlan.of(IconPlatform.DESKTOP, monochrome = false)

        assertThat(plan.pngs.map { it.path }).containsExactly(IconPlan.DESKTOP_PNG_PATH)
        assertThat(plan.icoPath).isEqualTo(IconPlan.DESKTOP_ICO_PATH)
        assertThat(plan.icnsPath).isEqualTo(IconPlan.DESKTOP_ICNS_PATH)
        assertThat(plan.icoSizes).isEqualTo(DesktopIconContainers.ICO_SIZES)
    }

    @Test
    fun `a background source adds one adaptive background layer per density and nothing else changes`() {
        val without = IconPlan.of(IconPlatform.ANDROID, monochrome = false).pngs
        val with = IconPlan.of(IconPlatform.ANDROID, monochrome = false, background = true).pngs
        val layers = with.filter { it.layer == IconLayer.BACKGROUND }

        assertThat(layers).hasSize(IconPlan.ANDROID_DENSITIES.size)
        assertThat(layers.associate { it.path to it.pixels }).containsEntry("mipmap-xxxhdpi/ic_launcher_background.png", 432)
        assertThat(with - layers.toSet()).isEqualTo(without)
        assertThat(without).noneMatch { it.layer == IconLayer.BACKGROUND }
    }
}
