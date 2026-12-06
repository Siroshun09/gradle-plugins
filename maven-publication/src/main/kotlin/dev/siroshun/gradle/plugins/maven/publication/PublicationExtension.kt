package dev.siroshun.gradle.plugins.maven.publication

import java.io.Serializable
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

data class License(val name: String, val url: String) : Serializable

data class Developer(val id: String, val name: String) : Serializable

/**
 * The `publication { }` block: what Maven Central requires in a POM, and nothing else.
 *
 * ```kotlin
 * publication {
 *     description = "A library that does X."
 *     github("Siroshun09/Codec4J")
 *     apache2()
 *     developer("Siroshun09")
 * }
 * ```
 */
abstract class PublicationExtension {

    abstract val description: Property<String>

    /** `owner/name`. The URL, the SCM and the issue tracker of the POM are derived from it. */
    abstract val githubRepository: Property<String>

    abstract val licenses: ListProperty<License>

    abstract val developers: ListProperty<Developer>

    fun github(repository: String) {
        githubRepository.set(repository)
    }

    fun apache2() = license("Apache License, Version 2.0", "https://www.apache.org/licenses/LICENSE-2.0")

    fun mit() = license("MIT License", "https://opensource.org/licenses/MIT")

    fun gplV3() = license("GNU General Public License, Version 3.0", "https://www.gnu.org/licenses/gpl-3.0.txt")

    fun license(name: String, url: String) {
        licenses.add(License(name, url))
    }

    @JvmOverloads
    fun developer(id: String, name: String = id) {
        developers.add(Developer(id, name))
    }
}
