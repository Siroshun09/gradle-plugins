package dev.siroshun.gradle.plugins.paper.plugin

import javax.inject.Inject
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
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
abstract class PaperPluginExtension @Inject constructor(private val project: Project) {

    private var givenPaperVersion: Provider<String>? = null

    /** The version of the Paper API given to [paper]; absent before `paper(...)`. */
    val paperVersion: Provider<String> = project.provider { givenPaperVersion?.orNull }

    private var givenMinecraftVersion: Provider<String>? = null

    /** The Minecraft version, derived from the Paper API; absent before `paper(...)`. It replaces `${minecraftVersion}` in the descriptor. */
    val minecraftVersion: Provider<String> = project.provider { givenMinecraftVersion?.orNull }

    /** The descriptor in the resources: `plugin.yml` (the default) or `paper-plugin.yml` (see [paperDescriptor]). */
    internal var descriptorFile = "plugin.yml"
        private set

    /** The name of the plugin jar, without `.jar`. The default is `<project>-<version>`. */
    abstract val jarName: Property<String>

    internal var luckPerms = false
        private set

    /** `runServer` loads the latest LuckPerms, downloaded when the task runs. */
    fun runWithLuckPerms() {
        luckPerms = true
    }

    /** Compiles against the Paper API (it is not bundled) and tests with it. */
    fun paper(api: Provider<MinimalExternalModuleDependency>) {
        project.dependencies.add("compileOnly", api)
        project.dependencies.add("testImplementation", api)
        setVersion(
            api.map {
                val constraint = it.versionConstraint
                listOf(constraint.requiredVersion, constraint.strictVersion, constraint.preferredVersion)
                    .firstOrNull { v -> v.isNotEmpty() } ?: throw noVersion(it.toString())
            }
        )
    }

    private fun setVersion(version: Provider<String>) {
        givenPaperVersion = version
        givenMinecraftVersion = version.map { MinecraftVersion.of(it) }
    }

    /** `paper-plugin.yml`. */
    fun paperDescriptor() {
        descriptorFile = "paper-plugin.yml"
    }
}

private fun noVersion(api: String) = GradleException(
    "Invalid Paper API version\n  $api has no fixed version to derive the Minecraft version from.\n" +
        "  Possible solution: give the catalog entry one version, e.g. paper = { module = \"io.papermc.paper:paper-api\", version = \"26.3.build.273-stable\" }."
)
