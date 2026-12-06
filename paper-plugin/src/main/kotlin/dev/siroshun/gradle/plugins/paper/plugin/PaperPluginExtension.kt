package dev.siroshun.gradle.plugins.paper.plugin

import javax.inject.Inject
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

    /** The descriptor in the resources: `plugin.yml` (Bukkit, the default) or `paper-plugin.yml`. */
    abstract val descriptorFile: Property<String>

    /** The name of the plugin jar, without `.jar`. The default is `<project>-<version>`. */
    abstract val jarName: Property<String>

    /** Compiles against the Paper API (it is not bundled) and tests with it. */
    fun paper(api: Provider<MinimalExternalModuleDependency>) {
        useApi(api)
        minecraftVersion.set(api.map { MinecraftVersion.of(it.versionConstraint.requiredVersion) })
    }

    /** Same, with a notation such as `"io.papermc.paper:paper-api:26.3.build.273-stable"`. */
    fun paper(notation: String) {
        useApi(notation)
        minecraftVersion.set(MinecraftVersion.of(notation.substringAfterLast(':')))
    }

    /** `plugin.yml` (the default). */
    fun bukkitDescriptor() {
        descriptorFile.set("plugin.yml")
    }

    /** `paper-plugin.yml`. */
    fun paperDescriptor() {
        descriptorFile.set("paper-plugin.yml")
    }

    private fun useApi(notation: Any) {
        dependencies.add("compileOnly", notation)
        dependencies.add("testImplementation", notation)
    }
}
