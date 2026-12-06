package dev.siroshun.gradle.plugins.paper.plugin

import dev.siroshun.gradle.plugins.plugin.jar.PluginJar
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * A Paper / Folia plugin: `jcommon`, the Paper API, the descriptor with the project version in it, and a jar that
 * bundles the `implementation` dependencies.
 *
 * `paperweight-userdev` and `run-paper` are applied by the repository; they are not touched here.
 */
abstract class PaperPluginPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        val extension = target.extensions.create("paperPlugin", PaperPluginExtension::class.java)
        extension.descriptorFile.convention("plugin.yml")
        PluginJar.apply(
            target,
            DEFAULT_RELEASE,
            extension.descriptorFile,
            extension.jarName,
            extension.minecraftVersion,
            ", or use paperDescriptor() if you have paper-plugin.yml"
        )
    }

    companion object {
        /** What the current Paper API needs. */
        const val DEFAULT_RELEASE = 25
    }
}
