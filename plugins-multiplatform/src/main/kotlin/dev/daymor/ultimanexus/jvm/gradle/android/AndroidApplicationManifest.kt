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

/**
 * Renders the manifest an Android application needs to be installable.
 *
 * The manifest is the piece with no sensible per-project content: every
 * application declares the same launcher activity block with a different label,
 * which is exactly the shape a convention should supply. Applications needing
 * more — a permission, a second activity, a file provider — write their own
 * `src/main/AndroidManifest.xml`, which the plugin then leaves alone.
 *
 * ```kotlin
 * val xml = AndroidApplicationManifest.render("Sample App")
 * ```
 */
object AndroidApplicationManifest {

    /**
     * The activity the generated manifest launches.
     *
     * Relative to the module's namespace, so an application supplies it by
     * declaring a class of this name in that package.
     */
    const val ACTIVITY_CLASS_NAME: String = ".MainActivity"

    /**
     * What the generated manifest declares beyond the launcher activity. Every field is optional, so the default is the
     * minimal manifest a stranger's application needs.
     *
     * @property applicationClass the `android:name` of the `Application`, relative or fully qualified; `null` for none.
     * @property redirect the provider-sign-in redirect to receive; `null` declares no redirect activity.
     * @property redirectActivity the class that receives the redirect, used only when [redirect] is set.
     * @property networkSecurityConfig whether to point the application at the generated network security
     *   configuration (`@xml/network_security_config`).
     * @property icon the `android:icon` resource reference, for example `@mipmap/ic_launcher`; `null` for the default.
     * @property roundIcon the `android:roundIcon` resource reference; `null` for none.
     * @property theme the `android:theme` reference, see [AndroidTheme.reference].
     */
    data class Options(
        val applicationClass: String? = null,
        val redirect: AndroidRedirect? = null,
        val redirectActivity: String = AndroidShell.REDIRECT_ACTIVITY,
        val networkSecurityConfig: Boolean = false,
        val icon: String? = null,
        val roundIcon: String? = null,
        val theme: String = "@android:style/Theme.${AndroidTheme.DEFAULT_PARENT}",
    )

    /**
     * The manifest declaring [ACTIVITY_CLASS_NAME] as the launcher.
     *
     * `INTERNET` is the one permission granted by default because an application
     * generated from this framework talks to a backend — without it the first
     * request fails at runtime with an error that names a socket rather than a
     * missing permission. It is a normal permission, so it prompts no one.
     *
     * The theme is a platform one rather than an AppCompat or Material entry,
     * because those come from libraries a Compose application does not
     * necessarily depend on — naming one would make the generated manifest fail
     * to resolve on an application that draws its own chrome.
     *
     * Backups are off: the default would copy the application's private storage,
     * including whatever a token store keeps, to a cloud backup the application
     * does not control. An application wanting them writes its own manifest.
     *
     * The theme is `DeviceDefault.NoActionBar` rather than `DeviceDefault.DayNight`:
     * the DayNight variant needs API 29, while this plugin's own default `minSdk`
     * is 24, so the two defaults contradicted each other and lint failed every
     * application that accepted them. `NoActionBar` has existed since API 14, keeps
     * the device's native look, and is the right frame for a Compose application,
     * which draws its own app bar. Dark mode is a Compose concern, not a manifest
     * one — a generated theme reads the system setting and recomposes.
     *
     * The redirect activity is exported, because the system browser must be able to start it, and it declares exactly
     * one `VIEW` filter for the validated scheme, host and path: another app can still start it with any intent, which
     * is why the activity itself must compare the address with the registered one before trusting it (the shell's
     * `RedirectUri.matches` does). An `https` redirect is marked `autoVerify` so Android checks it against the site's
     * `assetlinks.json`.
     *
     * @param  label the name shown under the launcher icon.
     * @param  options the optional declarations.
     * @return the manifest XML.
     */
    fun render(label: String, options: Options = Options()): String {

        val lines = mutableListOf<String>()

        lines += """<?xml version="1.0" encoding="utf-8"?>"""
        lines += "<!-- Generated; edit by adding src/main/AndroidManifest.xml, which replaces this file. -->"
        lines += """<manifest xmlns:android="http://schemas.android.com/apk/res/android">"""
        lines += ""
        lines += """    <uses-permission android:name="android.permission.INTERNET" />"""
        lines += ""
        lines += "    <application"
        options.applicationClass?.let { lines += """        android:name="${it.escapedForXml()}"""" }
        lines += """        android:allowBackup="false""""
        options.icon?.let { lines += """        android:icon="${it.escapedForXml()}"""" }
        options.roundIcon?.let { lines += """        android:roundIcon="${it.escapedForXml()}"""" }
        if (options.networkSecurityConfig) {
            lines += """        android:networkSecurityConfig="${AndroidNetworkSecurityConfig.MANIFEST_REFERENCE}""""
        }
        lines += """        android:label="${label.escapedForXml()}""""
        lines += """        android:supportsRtl="true""""
        lines += """        android:theme="${options.theme.escapedForXml()}">"""
        lines += ""
        lines += "        <activity"
        lines += """            android:name="$ACTIVITY_CLASS_NAME""""
        lines += """            android:exported="true""""
        lines += """            android:configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode">"""
        lines += "            <intent-filter>"
        lines += """                <action android:name="android.intent.action.MAIN" />"""
        lines += """                <category android:name="android.intent.category.LAUNCHER" />"""
        lines += "            </intent-filter>"
        lines += "        </activity>"
        options.redirect?.let { lines += redirectActivity(options.redirectActivity, it) }
        lines += "    </application>"
        lines += "</manifest>"

        return lines.joinToString("\n") + "\n"
    }

    private fun redirectActivity(activity: String, redirect: AndroidRedirect): List<String> {

        val verify = if (redirect.verifiable) " android:autoVerify=\"true\"" else ""
        val host = redirect.host?.let { """ android:host="${it.escapedForXml()}"""" }.orEmpty()

        return listOf(
            "",
            "        <!-- Receives a provider sign-in's redirect when the browser has no Auth Tab and a Custom Tab was",
            "             opened instead. The PKCE verifier is what makes a redirect another app intercepts useless to it. -->",
            "        <activity",
            """            android:name="${activity.escapedForXml()}"""",
            """            android:exported="true"""",
            """            android:theme="@android:style/Theme.Translucent.NoTitleBar">""",
            "            <intent-filter$verify>",
            """                <action android:name="android.intent.action.VIEW" />""",
            """                <category android:name="android.intent.category.DEFAULT" />""",
            """                <category android:name="android.intent.category.BROWSABLE" />""",
            """                <data android:scheme="${redirect.scheme.escapedForXml()}"$host android:path="${redirect.path.escapedForXml()}" />""",
            "            </intent-filter>",
            "        </activity>",
        )
    }

    private fun String.escapedForXml(): String =
        replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
