package dev.siroshun.gradle.plugins.velocity.plugin

import javax.inject.Inject
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider

/**
 * The `velocityPlugin { }` block.
 *
 * ```kotlin
 * velocityPlugin {
 *     velocity(libs.velocity.api)
 *     jarName = "WarnActions-${project.version}"
 * }
 * ```
 */
abstract class VelocityPluginExtension @Inject constructor(private val dependencies: DependencyHandler) {

    /** The name of the plugin jar, without `.jar`. The default is `<project>-<version>`. */
    abstract val jarName: Property<String>

    /** Compiles against the Velocity API (it is not bundled) and tests with it. */
    fun velocity(api: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("compileOnly", api)
        dependencies.add("testImplementation", api)
    }
}
