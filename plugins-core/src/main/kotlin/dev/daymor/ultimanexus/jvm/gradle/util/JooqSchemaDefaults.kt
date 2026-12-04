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
 * Reads the jOOQ codegen extension's settings the framework's processor must
 * agree with.
 *
 * The extension type is declared inside a precompiled script plugin, so it is
 * not on the compile classpath of the bundle that reads it. Its properties are
 * reached through the generic [Property] API instead, keeping the bundle free
 * of a compile-time dependency on the persistence plugin. The schema-extraction
 * switch itself is shared with other codegen plugins and set through
 * [SchemaExtractionDefaults].
 */
object JooqSchemaDefaults {

    private const val BASE_PACKAGE = "getBasePackage"

    /**
     * Returns the extension's `basePackage` property — the package the jOOQ code
     * generator emits `Tables` into.
     *
     * The annotation processor writes its generated adapter against that same
     * `Tables` class, so the two must name one package. Reading it back here lets
     * the build tell the processor the value it actually configured, instead of
     * both sides independently guessing a convention.
     *
     * @param  extension the `jooqCodegenConfig` extension instance.
     * @return           the `basePackage` property.
     */
    @Suppress("UNCHECKED_CAST")
    fun basePackageOf(extension: Any): Property<String> =
        extension.javaClass.getMethod(BASE_PACKAGE).invoke(extension) as Property<String>
}
