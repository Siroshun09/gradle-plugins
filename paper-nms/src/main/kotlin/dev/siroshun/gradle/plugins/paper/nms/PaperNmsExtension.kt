package dev.siroshun.gradle.plugins.paper.nms

import org.gradle.api.provider.Property

/**
 * The `paperNms { }` block. Without it the server's internals are in the plugin's code as well as its tests.
 *
 * ```kotlin
 * paperNms { inTestsOnly() }
 * ```
 */
abstract class PaperNmsExtension {

    /** Whether the server is added to the tests only. */
    abstract val testsOnly: Property<Boolean>

    /** The server's internals are in the tests only; the plugin itself is compiled against the Paper API alone. */
    fun inTestsOnly() {
        testsOnly.set(true)
    }
}
