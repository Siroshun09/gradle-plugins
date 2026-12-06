package dev.siroshun.gradle.plugins.jcommon

import javax.inject.Inject
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderConvertible

/** The `tests { }` block. Call `junit` once per project: every call adds its own BOM and dependencies. */
abstract class TestsExtension @Inject constructor(private val dependencies: DependencyHandler) {

    /** Runs the tests with JUnit Jupiter; [bom] is JUnit's BOM, which decides the versions of everything JUnit. */
    fun junit(bom: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("testImplementation", dependencies.platform(bom))
        addJupiter()
    }

    /** Same, for a catalog entry that also has child entries (such as `libs.junit` next to `libs.junit.bom`). */
    fun junit(bom: ProviderConvertible<MinimalExternalModuleDependency>) = junit(bom.asProvider())

    /** Same, with a notation such as `"org.junit:junit-bom:6.1.3"`. */
    fun junit(bom: String) {
        dependencies.add("testImplementation", dependencies.platform(bom))
        addJupiter()
    }

    private fun addJupiter() {
        dependencies.add("testImplementation", "org.junit.jupiter:junit-jupiter")
        // Gradle 9 does not provide the launcher any more; it has to be on the runtime classpath.
        dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
    }
}
