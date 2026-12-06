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

    internal var velocityVersion: Provider<String>? = null
        private set

    /** Compiles against the Velocity API (it is not bundled) and tests with it; `runVelocity` runs this version. */
    fun velocity(api: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("compileOnly", api)
        dependencies.add("testImplementation", api)
        velocityVersion = api.map { dependency ->
            val constraint = dependency.versionConstraint
            listOf(constraint.requiredVersion, constraint.strictVersion, constraint.preferredVersion)
                .firstOrNull { it.isNotEmpty() } ?: throw IllegalArgumentException(
                "Invalid Velocity API version\n  $dependency has no fixed version.\n" +
                    "  Possible solution: give the catalog entry one version, e.g. velocity-api = { module = \"com.velocitypowered:velocity-api\", version = \"4.3.1\" }."
            )
        }
    }
}
