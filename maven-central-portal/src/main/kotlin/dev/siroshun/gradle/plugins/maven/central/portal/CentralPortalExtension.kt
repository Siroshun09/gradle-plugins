package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.artifacts.dsl.DependencyHandler
import javax.inject.Inject

/**
 * The `centralPortal { }` block: which projects go into the bundle.
 *
 * ```kotlin
 * centralPortal { modules(":api", ":io-gson") }
 * ```
 *
 * Without it, the project that applies the plugin is bundled itself (a single-module repository).
 */
abstract class CentralPortalExtension @Inject constructor(private val dependencies: DependencyHandler) {

    internal val declaredPaths = linkedSetOf<String>()

    internal val declared get() = declaredPaths.isNotEmpty()

    /** Project paths whose `publication` is part of the bundle. Each must apply `maven-publication`. */
    fun modules(vararg paths: String) {
        paths.filter { declaredPaths.add(it) }
            .forEach { dependencies.add(MavenCentralPortalPlugin.MODULES, dependencies.project(mapOf("path" to it))) }
    }
}
