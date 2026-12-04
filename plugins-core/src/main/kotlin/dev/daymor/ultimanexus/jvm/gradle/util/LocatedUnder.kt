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
import org.gradle.api.file.FileTreeElement
import org.gradle.api.specs.Spec

/**
 * Matches the elements of a file tree located inside [directory] (an
 * absolute path), so a source set can be filtered by where a file lives
 * rather than by its path relative to its source root -- for example to
 * leave out a code generator's output directory.
 *
 * A named class rather than a lambda: a SAM lambda declared inside a
 * precompiled script plugin closes over the script instance, which the
 * configuration cache cannot serialize.
 */
class LocatedUnder(directory: String) : Spec<FileTreeElement> {

    private val root: File = File(directory).absoluteFile.normalize()

    override fun isSatisfiedBy(element: FileTreeElement): Boolean = element.file.absoluteFile.normalize().startsWith(root)
}
