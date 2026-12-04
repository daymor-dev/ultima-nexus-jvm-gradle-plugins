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

import org.gradle.api.provider.Property

/**
 * Turns on a codegen plugin's schema-extraction pass for a project whose
 * schema its own annotation processor emits.
 *
 * Every codegen plugin that feeds on processor output — jOOQ codegen reading
 * emitted SQL, protobuf codegen reading an emitted `.proto` — exposes the same
 * two properties: `schemaFromAnnotationProcessor` and `schemaProcessorOption`.
 * Those extension types are declared inside precompiled script plugins, so
 * they are not on the compile classpath of the bundle that configures them.
 * Their properties are reached through the generic [Property] API instead,
 * keeping the bundle free of a compile-time dependency on each codegen plugin.
 */
object SchemaExtractionDefaults {

    private const val FROM_PROCESSOR = "getSchemaFromAnnotationProcessor"

    private const val PROCESSOR_OPTION = "getSchemaProcessorOption"

    /**
     * Sets the extension's conventions so a project whose schema is emitted by
     * its own annotation processor needs no build-script wiring.
     *
     * Conventions rather than values, so an explicit setting in the consuming
     * build script still wins.
     *
     * @param extension       the codegen extension instance.
     * @param processorOption the `-A` option selecting the schema-only pass.
     */
    @Suppress("UNCHECKED_CAST")
    fun applyTo(extension: Any, processorOption: String) {
        val type = extension.javaClass
        (type.getMethod(FROM_PROCESSOR).invoke(extension) as Property<Boolean>)
            .convention(true)
        (type.getMethod(PROCESSOR_OPTION).invoke(extension) as Property<String>)
            .convention(processorOption)
    }
}
