package dev.siroshun.gradle.plugins.java.lib

import dev.siroshun.gradle.plugins.jcommon.JCommonPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaLibraryPlugin

/** A Java library: the base plus the `api` / `compileOnlyApi` configurations. */
abstract class JavaLibPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JCommonPlugin::class.java)
        target.plugins.apply(JavaLibraryPlugin::class.java)
    }
}
