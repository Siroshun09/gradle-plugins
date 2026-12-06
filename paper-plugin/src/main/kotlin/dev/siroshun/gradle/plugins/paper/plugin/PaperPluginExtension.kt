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

    /** The version of the Paper API given to [paper]; reading it before `paper(...)` is an error. */
    val paperVersion: Provider<String> = project.provider {
        givenPaperVersion?.get() ?: throw GradleException(
            "Invalid paperPlugin settings\n  The Paper version is not set.\n  Possible solution: call paper(...) in paperPlugin { }."
        )
    }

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
        setVersion(
            api.map {
                val constraint = it.versionConstraint
                listOf(constraint.requiredVersion, constraint.strictVersion, constraint.preferredVersion)
                    .firstOrNull { v -> v.isNotEmpty() } ?: throw noVersion(it.toString())
            }
        )
    }

    /** Same, with a notation such as `"io.papermc.paper:paper-api:26.3.build.273-stable"`. */
    fun paper(notation: String) {
        useApi(notation)
        val version = notation.split(':').getOrNull(2)?.substringBefore('@')?.takeIf { it.isNotEmpty() } ?: throw noVersion(notation)
        setVersion(project.provider { version })
    }

    private fun setVersion(version: Provider<String>) {
        givenPaperVersion = version
        minecraftVersion.set(version.map { MinecraftVersion.of(it) })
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
        project.dependencies.add("compileOnly", notation)
        project.dependencies.add("testImplementation", notation)
    }
}
