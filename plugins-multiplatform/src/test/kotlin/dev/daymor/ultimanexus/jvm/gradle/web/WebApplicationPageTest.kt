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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class WebApplicationPageTest {

    private companion object {

        const val TITLE = "Sample App"
        const val SCRIPT = "app-web.js"
        const val CJK_FONT = "fonts/NotoSansCJKjp-subset.otf"
    }

    @Test
    fun `the page loads the named bundle, which is the only thing that makes the build runnable`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).contains("""<script src="$SCRIPT"></script>""")
    }

    @Test
    fun `the page carries a container div, which is what ComposeViewport mounts into`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).contains("""<div id="${WebApplicationPage.CONTAINER_ID}"></div>""")
    }

    @Test
    fun `the page carries no canvas, because ComposeViewport creates its own inside the container`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html)
            .`as`("a hand-written canvas is what the superseded entry point wanted")
            .doesNotContain("<canvas")
    }

    @Test
    fun `the container fills the viewport, which ComposeViewport does not style for itself`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).contains("#${WebApplicationPage.CONTAINER_ID}")
        assertThat(html).contains("height: 100%")
    }

    @Test
    fun `the body has no margin, because a default one shows as a border the application cannot paint`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).contains("margin: 0")
    }

    @Test
    fun `the title is shown so a browser tab is not named after the file`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).contains("<title>$TITLE</title>")
    }

    @Test
    fun `a title containing markup is escaped rather than ending the element early`() {
        val html = WebApplicationPage.render("Fish & <Chips>", SCRIPT)

        assertThat(html).contains("<title>Fish &amp; &lt;Chips&gt;</title>")
        assertThat(html).doesNotContain("<Chips>")
    }

    @Test
    fun `a quote in the script name is escaped rather than ending the attribute early`() {
        val html = WebApplicationPage.render(TITLE, """a".js""")

        assertThat(html).contains("""src="a&quot;.js"""")
    }

    @Test
    fun `the page declares a doctype and a viewport so a phone does not render it zoomed out`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).startsWith("<!DOCTYPE html>")
        assertThat(html).contains("name=\"viewport\"")
    }

    @Test
    fun `the bundle is named after the module so two applications on one host do not collide`() {
        assertThat(WebApplicationPage.scriptFileNameFor("app-web")).isEqualTo("app-web.js")
    }

    @Test
    fun `a named font is preloaded, because Skia has no system fonts and non-Latin text is boxes without one`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT, listOf(CJK_FONT))

        assertThat(html)
            .`as`("the browser must fetch the face in parallel with the bundle, not after the first frame")
            .contains("""<link rel="preload" href="$CJK_FONT" as="font" type="font/otf" crossorigin>""")
    }

    @Test
    fun `every named font is preloaded, so a second script is not needed for a second face`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT, listOf(CJK_FONT, "fonts/NotoSansArabic.otf"))

        assertThat(html).contains(CJK_FONT).contains("fonts/NotoSansArabic.otf")
        assertThat(html.windowed(size = "rel=\"preload\"".length).count { it == "rel=\"preload\"" })
            .`as`("one link per font")
            .isEqualTo(2)
    }

    @Test
    fun `no fonts means no link, so a Latin-only application pays for no fetch it never uses`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).doesNotContain("rel=\"preload\"")
    }

    @Test
    fun `no head declarations means no icon, manifest or theme colour, so the default page is unchanged`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT)

        assertThat(html).doesNotContain("rel=\"icon\"").doesNotContain("rel=\"manifest\"")
            .doesNotContain("theme-color").doesNotContain("apple-touch-icon")
    }

    @Test
    fun `a declared icon, manifest and touch icon become link elements in the head`() {
        val head = WebPageHead(icons = listOf(WebIcon.parse("logo.svg")), manifest = "site.webmanifest", appleTouchIcon = "touch.png")

        val html = WebApplicationPage.render(TITLE, SCRIPT, head = head)

        assertThat(html)
            .contains("""<link rel="icon" href="logo.svg" type="image/svg+xml">""")
            .contains("""<link rel="manifest" href="site.webmanifest">""")
            .contains("""<link rel="apple-touch-icon" href="touch.png">""")
        assertThat(html.indexOf("rel=\"icon\"")).isLessThan(html.indexOf("</head>"))
    }

    @Test
    fun `an icon with sizes becomes one link with its type and sizes, beside the others in order`() {
        val head = WebPageHead(icons = listOf("favicon.svg", "favicon-32.png|32x32").map(WebIcon::parse))

        val html = WebApplicationPage.render(TITLE, SCRIPT, head = head)

        val svg = html.indexOf("""<link rel="icon" href="favicon.svg" type="image/svg+xml">""")
        val png = html.indexOf("""<link rel="icon" href="favicon-32.png" type="image/png" sizes="32x32">""")
        assertThat(svg).isNotNegative().isLessThan(png)
    }

    @Test
    fun `an icon of an unknown extension is linked without a type rather than a wrong one`() {
        assertThat(WebIcon.parse("mark.xyz")).isEqualTo(WebIcon("mark.xyz", null, null))
    }

    @Test
    fun `a theme colour becomes a meta element`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT, head = WebPageHead(themeColor = "#1a1a2e"))

        assertThat(html).contains("""<meta name="theme-color" content="#1a1a2e">""")
        assertThat(html).doesNotContain("rel=\"icon\"")
    }

    @Test
    fun `head values are escaped rather than ending the attribute early`() {
        val html = WebApplicationPage.render(TITLE, SCRIPT, head = WebPageHead(icons = listOf(WebIcon("""a".png"""))))

        assertThat(html).contains("""href="a&quot;.png"""")
    }
}
