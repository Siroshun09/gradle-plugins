package dev.siroshun.gradle.plugins.paper.nms

import dev.siroshun.gradle.plugins.paper.plugin.PaperPluginExtension
import dev.siroshun.gradle.plugins.paper.plugin.PaperPluginPlugin
import io.papermc.paperweight.userdev.PaperweightUser
import io.papermc.paperweight.userdev.ReobfArtifactConfiguration
import io.papermc.paperweight.userdev.PaperweightUserDependenciesExtension
import io.papermc.paperweight.userdev.PaperweightUserExtension
import org.gradle.api.GradleException
import dev.siroshun.gradle.plugins.jcommon.Describe
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Uses the server's internals (NMS) in a Paper plugin: `paper-plugin` plus paperweight-userdev with the dev bundle of
 * the Paper version given to `paper(...)`.
 *
 * paperweight is applied once the build script has been evaluated, because run-paper resolves the dev bundle as soon
 * as paperweight is applied, and the Paper version is known only after `paperPlugin { paper(...) }`.
 */
abstract class PaperNmsPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.tasks.withType(Describe::class.java).configureEach { type.set("paper-nms") }
        target.plugins.apply(PaperPluginPlugin::class.java)
        val extension = target.extensions.create("paperNms", PaperNmsExtension::class.java)

        target.afterEvaluate {
            val version = extensions.getByType(PaperPluginExtension::class.java).paperVersion
            if (!version.isPresent) {
                throw GradleException(
                    "Invalid paperPlugin settings\n  The Paper version is not set.\n  Possible solution: call paper(...) in paperPlugin { }."
                )
            }
            plugins.apply(PaperweightUser::class.java)
            val bundles = dependencies.extensions.getByType(PaperweightUserDependenciesExtension::class.java)
            extension.folia?.let { bundles.foliaDevBundle(it) } ?: bundles.paperDevBundle(version)
            if (extension.mojangProduction) {
                extensions.getByType(PaperweightUserExtension::class.java)
                    .reobfArtifactConfiguration.set(ReobfArtifactConfiguration.MOJANG_PRODUCTION)
            }
            if (extension.testsOnly) {
                extensions.getByType(PaperweightUserExtension::class.java)
                    .addServerDependencyTo.set(setOf(configurations.getByName("testImplementation")))
            }
        }
    }
}
