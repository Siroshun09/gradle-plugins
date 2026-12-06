package dev.siroshun.gradle.plugins.paper.plugin

import javax.inject.Inject
import org.gradle.api.GradleException
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider

/**
 * The `paperPlugin { }` block.
 *
 * ```kotlin
 * paperPlugin {
 *     paper(libs.paper)
 *     jarName = "NoPhantom-${project.version}"
 * }
 * ```
 */
abstract class PaperPluginExtension @Inject constructor(private val dependencies: DependencyHandler) {

    /** The Minecraft version, derived from the Paper API. It replaces `${minecraftVersion}` in the descriptor. */
    abstract val minecraftVersion: Property<String>

    /** The descriptor in the resources: `plugin.yml` (the default) or `paper-plugin.yml` (see [paperDescriptor]). */
    abstract val descriptorFile: Property<String>

    /** The name of the plugin jar, without `.jar`. The default is `<project>-<version>`. */
    abstract val jarName: Property<String>

    /** Whether `runServer` also loads the latest LuckPerms (see [runWithLuckPerms]). */
    abstract val luckPerms: Property<Boolean>

    /** `runServer` loads the latest LuckPerms, downloaded when the task runs. */
    fun runWithLuckPerms() {
        luckPerms.set(true)
    }

    /** Compiles against the Paper API (it is not bundled) and tests with it. */
    fun paper(api: Provider<MinimalExternalModuleDependency>) {
        useApi(api)
        minecraftVersion.set(
            api.map {
                val constraint = it.versionConstraint
                MinecraftVersion.of(
                    listOf(constraint.requiredVersion, constraint.strictVersion, constraint.preferredVersion)
                        .firstOrNull { v -> v.isNotEmpty() } ?: throw noVersion(it.toString())
                )
            }
        )
    }

    /** Same, with a notation such as `"io.papermc.paper:paper-api:26.3.build.273-stable"`. */
    fun paper(notation: String) {
        useApi(notation)
        val version = notation.split(':').getOrNull(2)?.substringBefore('@')
        minecraftVersion.set(MinecraftVersion.of(version?.takeIf { it.isNotEmpty() } ?: throw noVersion(notation)))
    }

    /** `paper-plugin.yml`. */
    fun paperDescriptor() {
        descriptorFile.set("paper-plugin.yml")
    }

    private fun noVersion(api: String) = GradleException(
        "Invalid Paper API version\n  $api has no fixed version to derive the Minecraft version from.\n" +
            "  Possible solution: declare it with one version, e.g. \"io.papermc.paper:paper-api:26.3.build.273-stable\"."
    )

    private fun useApi(notation: Any) {
        dependencies.add("compileOnly", notation)
        dependencies.add("testImplementation", notation)
    }
}
