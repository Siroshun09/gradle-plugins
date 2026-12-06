package dev.siroshun.gradle.plugins.paper.plugin

import dev.siroshun.gradle.plugins.plugin.jar.PluginJar
import dev.siroshun.gradle.plugins.jcommon.Describe
import org.gradle.api.Plugin
import org.gradle.api.Project
import xyz.jpenilla.runpaper.RunPaperPlugin
import xyz.jpenilla.runpaper.task.RunServer

/**
 * A Paper / Folia plugin: `jcommon`, the Paper API, the descriptor with the project version in it, and a jar that
 * bundles the `implementation` dependencies.
 *
 * `run-paper` is applied here; the server's internals (NMS) are the `paper-nms` plugin.
 */
abstract class PaperPluginPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.tasks.withType(Describe::class.java).configureEach { type.set("paper-plugin") }
        val extension = target.extensions.create("paperPlugin", PaperPluginExtension::class.java, target)
        extension.descriptorFile.convention("plugin.yml")
        extension.luckPerms.convention(false)
        target.plugins.apply(RunPaperPlugin::class.java)
        PluginJar.apply(
            target,
            DEFAULT_RELEASE,
            extension.descriptorFile,
            extension.jarName,
            extension.minecraftVersion,
            ", or use paperDescriptor() if you have paper-plugin.yml"
        )

        val runServer = target.tasks.named("runServer", RunServer::class.java)
        runServer.configure { version.convention(extension.minecraftVersion) }
        val luckPerms = target.tasks.register("downloadLuckPerms", DownloadLuckPerms::class.java) {
            description = "Downloads the latest LuckPerms for runServer."
            metadataUrl.convention(DownloadLuckPerms.METADATA_URL)
            jar.convention(target.layout.buildDirectory.file("run-plugins/LuckPerms.jar"))
        }
        runServer.configure {
            pluginJars.from(extension.luckPerms.map { enabled -> target.files(if (enabled) listOf(luckPerms.flatMap { it.jar }) else emptyList<Any>()) })
        }
    }

    companion object {
        /** What the current Paper API needs. */
        const val DEFAULT_RELEASE = 25
    }
}
