package dev.siroshun.gradle.plugins.velocity.plugin

import dev.siroshun.gradle.plugins.plugin.jar.PluginJar
import dev.siroshun.gradle.plugins.jcommon.Describe
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * A Velocity plugin: `jcommon`, the Velocity API, `velocity-plugin.json` with the project version in it, and a jar
 * that bundles the `implementation` dependencies.
 */
abstract class VelocityPluginPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.tasks.withType(Describe::class.java).configureEach { type.set("velocity-plugin") }
        val extension = target.extensions.create("velocityPlugin", VelocityPluginExtension::class.java)
        val descriptor = target.objects.property(String::class.java).convention("velocity-plugin.json")
        PluginJar.apply(target, DEFAULT_RELEASE, descriptor, extension.jarName, target.objects.property(String::class.java), "")
    }

    companion object {
        /** What the current Velocity API (4.x) needs. */
        const val DEFAULT_RELEASE = 25
    }
}
