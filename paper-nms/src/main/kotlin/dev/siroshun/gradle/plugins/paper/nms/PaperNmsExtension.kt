package dev.siroshun.gradle.plugins.paper.nms

import org.gradle.api.provider.Provider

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

    internal var mojangProduction = false
        private set

    internal var folia: Provider<String>? = null
        private set

    /** The jar keeps Mojang's names (what paperweight-userdev calls `MOJANG_PRODUCTION`) instead of being reobfuscated. */
    fun mojangProduction() {
        mojangProduction = true
    }

    /** The server's internals are Folia's: the dev bundle of this Folia version, not of the Paper version. */
    fun folia(version: Provider<String>) {
        folia = version
    }

    /** The server's internals are in the tests only; the plugin itself is compiled against the Paper API alone. */
    fun inTestsOnly() {
        testsOnly = true
    }
}
