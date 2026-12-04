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

package dev.daymor.ultimanexus.jvm.gradle.settings

import dev.daymor.ultimanexus.jvm.gradle.util.CentralBundles
import nmcp.NmcpAggregationExtension
import org.gradle.api.GradleException
import org.gradle.api.IsolatedAction
import org.gradle.api.Project

/**
 * Registers the Maven Central bundle task (`centralBundles`) on the root project, over the publications the nmcp
 * aggregation collects, and guards the single-bundle upload of nmcp against the 1 GB limit. An Isolated Projects
 * action: it changes only the project it is handed.
 */
class RegisterCentralBundles : IsolatedAction<Project> {
    override fun execute(target: Project) {
        if (target.path != ROOT_PATH) return
        val aggregation = target.extensions.findByType(NmcpAggregationExtension::class.java)
            ?: throw GradleException("The nmcp aggregation extension is missing from the root project.")
        CentralBundles.register(target, aggregation.allFiles)
        CentralBundles.guardSingleBundleUpload(target, aggregation.allFiles)
    }

    private companion object {
        private const val serialVersionUID = 1L
        private const val ROOT_PATH = ":"
    }
}
