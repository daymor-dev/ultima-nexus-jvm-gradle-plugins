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
 * The Android network security configuration of an application.
 *
 * Since Android 9 (API 28) cleartext traffic is refused by default, which is the right default: nothing leaves the
 * device unencrypted. A development build that talks to a backend on the development machine (`adb reverse` makes
 * `localhost` the host machine; the emulator reaches it at `10.0.2.2`) needs an exception, and the exception must
 * name each host. This renders exactly that and nothing wider: no wildcard, no sub-domains, no base-config override.
 */
object AndroidNetworkSecurityConfig {

    /** The resource name the manifest refers to, `@xml/network_security_config`. */
    const val RESOURCE_NAME: String = "network_security_config"

    /** The path of the file under a resource directory. */
    const val RESOURCE_PATH: String = "xml/$RESOURCE_NAME.xml"

    /** The manifest attribute value pointing at the generated resource. */
    const val MANIFEST_REFERENCE: String = "@xml/$RESOURCE_NAME"

    /** More than this is a policy mistake, not a development convenience. */
    const val MAX_HOSTS: Int = 16

    private val DNS_NAME = Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*")

    private val IPV4 = Regex("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})")

    /** Matches every address of the machine, so it is not a host anyone can mean by name. */
    private const val UNSPECIFIED_ADDRESS = "0.0.0.0"

    /**
     * Parses and validates a comma-separated host list.
     *
     * @param raw the configured value, `null` or blank for none.
     * @return the distinct lower-case hosts in the order given; empty means "refuse cleartext everywhere".
     * @throws IllegalArgumentException when an entry is not a plain host name or IPv4 address.
     */
    fun parseHosts(raw: String?): List<String> {

        val hosts = raw.orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()

        require(hosts.size <= MAX_HOSTS) { "ultimaNexusJvm.android.cleartextHosts names ${hosts.size} hosts; at most $MAX_HOSTS are accepted." }
        hosts.forEach { host ->
            require(isHost(host)) {
                "ultimaNexusJvm.android.cleartextHosts entry '$host' is not a plain host name or IPv4 address " +
                    "(no scheme, port, path or wildcard, and not $UNSPECIFIED_ADDRESS)."
            }
        }
        return hosts
    }

    private fun isHost(host: String): Boolean {

        if (host == UNSPECIFIED_ADDRESS) {
            return false
        }
        val octets = IPV4.matchEntire(host)?.groupValues?.drop(1)

        return if (octets != null) octets.all { it.toInt() in 0..255 } else DNS_NAME.matches(host) && host.length <= 253
    }

    /**
     * The configuration file.
     *
     * @param hosts the validated hosts; must not be empty.
     * @return the XML text.
     */
    fun render(hosts: List<String>): String {

        require(hosts.isNotEmpty()) { "A network security configuration needs at least one host." }
        hosts.forEach { host -> require(isHost(host)) { "'$host' is not a plain host name or IPv4 address." } }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<!-- Generated from ultimaNexusJvm.android.cleartextHosts. Cleartext is permitted to the hosts listed")
            appendLine("     here ALONE; every other host keeps the platform default, which refuses it. -->")
            appendLine("<network-security-config>")
            appendLine("""    <domain-config cleartextTrafficPermitted="true">""")
            hosts.forEach { host -> appendLine("""        <domain includeSubdomains="false">$host</domain>""") }
            appendLine("    </domain-config>")
            appendLine("</network-security-config>")
        }
    }
}
