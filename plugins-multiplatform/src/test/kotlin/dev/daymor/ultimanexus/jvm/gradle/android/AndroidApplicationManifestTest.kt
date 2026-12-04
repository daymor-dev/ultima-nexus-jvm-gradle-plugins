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

package dev.daymor.ultimanexus.jvm.gradle.android

import javax.xml.parsers.DocumentBuilderFactory
import org.junit.jupiter.api.Test
import dev.daymor.ultimanexus.jvm.gradle.config.Defaults
import org.assertj.core.api.Assertions.assertThat

/**
 * Unit tests for the generated Android manifest.
 */
class AndroidApplicationManifestTest {

    private companion object {

        /** The label a generated manifest is rendered with. */
        private const val LABEL = "Sample App"

        /** The API level {@code @android:style/Theme.DeviceDefault.DayNight} was introduced at. */
        private const val DAY_NIGHT_API_LEVEL = 29
    }

    private fun parsed(xml: String) =
        DocumentBuilderFactory.newInstance()
            .also { factory -> factory.isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(xml.byteInputStream())

    @Test
    fun shouldParseAsXmlSoTheBuildDoesNotFailOnTheGeneratedFile() {
        val document = parsed(AndroidApplicationManifest.render(LABEL))

        assertThat(document.documentElement.tagName).isEqualTo("manifest")
    }

    @Test
    fun shouldDeclareALauncherActivitySoTheApplicationIsInstallable() {
        val xml = AndroidApplicationManifest.render(LABEL)

        assertThat(xml).contains("android:name=\"${AndroidApplicationManifest.ACTIVITY_CLASS_NAME}\"")
            .contains("android.intent.action.MAIN")
            .contains("android.intent.category.LAUNCHER")
            .`as`("an activity reachable from the launcher must be exported")
            .contains("android:exported=\"true\"")
    }

    @Test
    fun shouldRequestNetworkAccessSoTheFirstBackendCallDoesNotFail() {
        assertThat(AndroidApplicationManifest.render(LABEL))
            .contains("android.permission.INTERNET")
    }

    @Test
    fun shouldKeepPrivateStorageOutOfCloudBackups() {
        assertThat(AndroidApplicationManifest.render(LABEL))
            .`as`("a token store must not be copied to a backup the application does not control")
            .contains("android:allowBackup=\"false\"")
    }

    @Test
    fun shouldNameOnlyAPlatformThemeSoNoExtraLibraryIsRequired() {
        assertThat(AndroidApplicationManifest.render(LABEL))
            .contains("@android:style/")
            .doesNotContain("Theme.AppCompat")
            .doesNotContain("Theme.Material")
    }

    @Test
    fun shouldNameTheThemeThatWorksAtTheDefaultMinSdk() {
        assertThat(Defaults.AndroidApp.DEFAULT_MIN_SDK)
            .`as`("DayNight needs API 29; NoActionBar has existed since API 14")
            .isLessThan(DAY_NIGHT_API_LEVEL)

        assertThat(AndroidApplicationManifest.render(LABEL)).doesNotContain("DayNight")
    }

    @Test
    fun shouldEscapeALabelThatWouldOtherwiseBreakTheDocument() {
        val xml = AndroidApplicationManifest.render("Rock & \"Roll\" <b>")

        assertThat(parsed(xml).documentElement.tagName).isEqualTo("manifest")
        assertThat(xml).contains("Rock &amp; &quot;Roll&quot; &lt;b&gt;")
    }

    @Test
    fun shouldDeclareNeitherAnApplicationClassNorARedirectByDefault() {
        val xml = AndroidApplicationManifest.render(LABEL)

        assertThat(xml).doesNotContain("android:networkSecurityConfig")
            .doesNotContain("AuthRedirectActivity")
            .doesNotContain("android.intent.action.VIEW")
            .doesNotContain("android:icon")
            .contains("android:name=\"${AndroidApplicationManifest.ACTIVITY_CLASS_NAME}\"")
        assertThat(
            parsed(xml).getElementsByTagName("application").item(0).attributes
                .getNamedItemNS("http://schemas.android.com/apk/res/android", "name")
        ).`as`("the application element names no class unless one is configured").isNull()
    }

    @Test
    fun shouldRegisterTheApplicationClassIconsAndNetworkSecurityConfig() {
        val options = AndroidApplicationManifest.Options(
            applicationClass = ".TicketsApplication",
            networkSecurityConfig = true,
            icon = "@mipmap/ic_launcher",
            roundIcon = "@mipmap/ic_launcher_round",
        )
        val xml = AndroidApplicationManifest.render(LABEL, options)
        val application = parsed(xml).getElementsByTagName("application").item(0)

        fun attribute(name: String) =
            application.attributes.getNamedItemNS("http://schemas.android.com/apk/res/android", name)?.nodeValue

        assertThat(attribute("name")).isEqualTo(".TicketsApplication")
        assertThat(attribute("networkSecurityConfig")).isEqualTo("@xml/network_security_config")
        assertThat(attribute("icon")).isEqualTo("@mipmap/ic_launcher")
        assertThat(attribute("roundIcon")).isEqualTo("@mipmap/ic_launcher_round")
        assertThat(attribute("allowBackup")).isEqualTo("false")
    }

    @Test
    fun shouldDeclareAnExportedRedirectActivityWithExactlyTheRegisteredFilter() {
        val redirect = AndroidRedirect.parse("com.example.tickets:/oauth2redirect")
        val xml = AndroidApplicationManifest.render(LABEL, AndroidApplicationManifest.Options(redirect = redirect))
        val document = parsed(xml)
        val activities = document.getElementsByTagName("activity")
        val redirectActivity = (0 until activities.length).map { activities.item(it) }.single { node ->
            node.attributes.getNamedItemNS("http://schemas.android.com/apk/res/android", "name").nodeValue ==
                AndroidShell.REDIRECT_ACTIVITY
        }
        val data = document.getElementsByTagName("data")

        assertThat(redirectActivity.attributes.getNamedItemNS("http://schemas.android.com/apk/res/android", "exported").nodeValue)
            .isEqualTo("true")
        assertThat(data.length).isEqualTo(1)
        assertThat(data.item(0).attributes.getNamedItemNS("http://schemas.android.com/apk/res/android", "scheme").nodeValue)
            .isEqualTo("com.example.tickets")
        assertThat(data.item(0).attributes.getNamedItemNS("http://schemas.android.com/apk/res/android", "path").nodeValue)
            .isEqualTo("/oauth2redirect")
        assertThat(xml).contains("android.intent.category.BROWSABLE").doesNotContain("autoVerify")
    }

    @Test
    fun shouldMarkAnHttpsRedirectForVerification() {
        val redirect = AndroidRedirect.parse("https://app.example.com/oauth2redirect")
        val xml = AndroidApplicationManifest.render(LABEL, AndroidApplicationManifest.Options(redirect = redirect))

        assertThat(xml).contains("android:autoVerify=\"true\"")
            .contains("android:host=\"app.example.com\"")
        assertThat(parsed(xml).documentElement.tagName).isEqualTo("manifest")
    }

    @Test
    fun shouldNameACustomRedirectActivity() {
        val redirect = AndroidRedirect.parse("com.example.tickets:/oauth2redirect")
        val options = AndroidApplicationManifest.Options(redirect = redirect, redirectActivity = ".FederatedRedirectActivity")

        assertThat(AndroidApplicationManifest.render(LABEL, options))
            .contains("android:name=\".FederatedRedirectActivity\"")
            .doesNotContain("AuthRedirectActivity")
    }
}
