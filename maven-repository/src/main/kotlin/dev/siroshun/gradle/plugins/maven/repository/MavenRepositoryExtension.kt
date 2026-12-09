package dev.siroshun.gradle.plugins.maven.repository

import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.file.DirectoryProperty
import javax.inject.Inject

/**
 * The `mavenRepository { }` block: which projects are collected, and where.
 *
 * ```kotlin
 * mavenRepository {
 *     modules(":api", ":io-gson")
 *     directory = layout.projectDirectory.dir("repository")
 * }
 * ```
 */
abstract class MavenRepositoryExtension @Inject constructor(private val dependencies: DependencyHandler) {

    /** The directory the Maven repository layout is copied into. Files already there are kept. */
    abstract val directory: DirectoryProperty

    private val declared = linkedSetOf<String>()

    internal val declaredCount get() = declared.size

    /** Project paths whose `publication` is collected. Each must apply `maven-publication`. */
    fun modules(vararg paths: String) {
        paths.filter { declared.add(it) }.forEach { dependencies.add(MavenRepositoryPlugin.MODULES, dependencies.project(mapOf("path" to it))) }
    }
}
