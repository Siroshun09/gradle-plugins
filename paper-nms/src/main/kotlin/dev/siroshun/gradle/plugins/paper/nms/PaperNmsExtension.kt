package dev.siroshun.gradle.plugins.paper.nms

/**
 * The `paperNms { }` block. Without it the server's internals are in the plugin's code as well as its tests.
 *
 * ```kotlin
 * paperNms { inTestsOnly() }
 * ```
 */
abstract class PaperNmsExtension {

    internal var testsOnly = false
        private set

    /** The server's internals are in the tests only; the plugin itself is compiled against the Paper API alone. */
    fun inTestsOnly() {
        testsOnly = true
    }
}
