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

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Starts the backing services a Docker Compose file declares and reports where
 * they ended up listening.
 *
 * Spring Boot's Docker Compose support does this for `bootRun`, but it is a
 * `developmentOnly` dependency and so is deliberately absent from the packaged
 * jar. Anything running that jar — an AOT training run, a native binary — has
 * no such support and needs the services already up and addressed explicitly.
 * Without this, every consuming project hand-writes the same "start compose,
 * find the mapped port, pass a JDBC URL" preamble into its own build script.
 *
 * A compose file that pins no host port lets Docker choose a free one, which is
 * what stops two projects' databases from colliding; the price is that the port
 * is not knowable until the container is running, hence [mappedPort].
 */
object DockerComposeServices {

    /** How long to wait for a compose command before giving up. */
    private const val COMMAND_TIMEOUT_SECONDS = 180L

    /** The container port a service is addressed on, when none is stated. */
    const val DEFAULT_DATABASE_PORT = 5432

    /**
     * Starts every service in [composeFile], returning `true` when Docker was
     * reachable and the services came up.
     *
     * A failure here is never fatal: the caller degrades to whatever it would
     * have done without the services, rather than failing a build because
     * Docker happens not to be running.
     */
    fun up(composeFile: File): Boolean =
        run(listOf("docker", "compose", "-f", composeFile.absolutePath, "up", "-d", "--wait"), composeFile) != null

    /** Stops the services started from [composeFile] and removes their volumes. */
    fun down(composeFile: File) {
        run(listOf("docker", "compose", "-f", composeFile.absolutePath, "down", "-v"), composeFile)
    }

    /**
     * Returns the host port [containerPort] of [service] is published on, or
     * `null` when the service is not running or Docker is unreachable.
     */
    fun mappedPort(composeFile: File, service: String, containerPort: Int): Int? {
        val output = run(
            listOf("docker", "compose", "-f", composeFile.absolutePath, "port", service, containerPort.toString()),
            composeFile
        ) ?: return null
        return output.trim().substringAfterLast(':').toIntOrNull()
    }

    private fun run(command: List<String>, composeFile: File): String? =
        try {
            val process = ProcessBuilder(command)
                .directory(composeFile.parentFile)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                null
            } else if (process.exitValue() == 0) {
                output
            } else {
                null
            }
        } catch (_: java.io.IOException) {
            null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
}
