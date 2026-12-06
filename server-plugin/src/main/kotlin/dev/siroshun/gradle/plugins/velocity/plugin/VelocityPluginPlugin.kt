package dev.siroshun.gradle.plugins.velocity.plugin

import dev.siroshun.gradle.plugins.plugin.jar.PluginJar
import dev.siroshun.gradle.plugins.jcommon.Describe
import org.gradle.api.Plugin
import org.gradle.api.Project
import xyz.jpenilla.runvelocity.RunVelocityPlugin
import xyz.jpenilla.runvelocity.task.RunVelocity

/**
 * A Velocity plugin: `jcommon`, the Velocity API (and `runVelocity` of run-velocity with its version), `velocity-plugin.json` with the project version in it, and a jar
 * that bundles the `implementation` dependencies.
 */
abstract class VelocityPluginPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.tasks.withType(Describe::class.java).configureEach { type.set("velocity-plugin") }
        val extension = target.extensions.create("velocityPlugin", VelocityPluginExtension::class.java)
        val descriptor = target.provider { "velocity-plugin.json" }
        target.plugins.apply(RunVelocityPlugin::class.java)
        PluginJar.apply(target, DEFAULT_RELEASE, descriptor, extension.jarName, target.objects.property(String::class.java), "")
        target.tasks.named("runVelocity", RunVelocity::class.java) {
            version.convention(target.provider { extension.velocityVersion?.orNull })
        }
    }

    companion object {
        /** What the current Velocity API (4.x) needs. */
        const val DEFAULT_RELEASE = 25
    }
}
