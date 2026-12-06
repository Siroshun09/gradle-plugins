package dev.siroshun.gradle.plugins.paper.plugin

import javax.inject.Inject
import io.papermc.paperweight.userdev.PaperweightUser
import io.papermc.paperweight.userdev.PaperweightUserDependenciesExtension
import io.papermc.paperweight.userdev.PaperweightUserExtension
import org.gradle.api.GradleException
import org.gradle.api.Project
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
abstract class PaperPluginExtension @Inject constructor(
    private val project: Project,
    private val dependencies: DependencyHandler,
) {

    private var internalsCall: String? = null

    /** The version of the Paper API given to [paper]. */
    abstract val paperVersion: Property<String>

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
        setVersion(project.provider { notation.split(':').getOrNull(2)?.substringBefore('@')?.takeIf { it.isNotEmpty() } ?: throw noVersion(notation) })
    }

    /**
     * Uses the server's internals (NMS) in the plugin, through paperweight-userdev's dev bundle of the Paper version.
     * Call it after [paper]. paperweight is applied here: do not apply it yourself.
     */
    fun internals() {
        applyPaperweight("internals()")
    }

    /** Uses the server's internals in the tests only; the plugin itself is compiled against the Paper API alone. */
    fun internalsInTests() {
        if (applyPaperweight("internalsInTests()")) {
            project.extensions.getByType(PaperweightUserExtension::class.java)
                .addServerDependencyTo.set(setOf(project.configurations.getByName("testImplementation")))
        }
    }

    /** @return false when [call] was already made */
    private fun applyPaperweight(call: String): Boolean {
        if (internalsCall == call) {
            return false
        }
        if (internalsCall != null) {
            throw GradleException(
                "Conflicting paperPlugin settings\n  $call and $internalsCall were both called.\n" +
                    "  Possible solution: call only one of internals() and internalsInTests()."
            )
        }
        if (!paperVersion.isPresent) {
            throw GradleException(
                "Invalid paperPlugin settings\n  $call needs the Paper version.\n  Possible solution: call paper(...) before $call."
            )
        }
        internalsCall = call
        project.plugins.apply(PaperweightUser::class.java)
        project.dependencies.extensions.getByType(PaperweightUserDependenciesExtension::class.java).paperDevBundle(paperVersion)
        return true
    }

    private fun setVersion(version: Provider<String>) {
        paperVersion.set(version)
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
        dependencies.add("compileOnly", notation)
        dependencies.add("testImplementation", notation)
    }
}
