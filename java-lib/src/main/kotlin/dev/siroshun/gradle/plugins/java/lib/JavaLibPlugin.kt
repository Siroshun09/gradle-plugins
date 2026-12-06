package dev.siroshun.gradle.plugins.java.lib

import dev.siroshun.gradle.plugins.jcommon.JCommonPlugin
import dev.siroshun.gradle.plugins.maven.central.portal.MavenCentralPortalPlugin
import dev.siroshun.gradle.plugins.maven.publication.MavenPublicationPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaLibraryPlugin

/**
 * A Java library: the base, the `api` / `compileOnlyApi` configurations and `publication { }`.
 *
 * Uploading to the Central Portal is a concern of the repository, so it is applied to the root project only. A
 * multi-module repository whose root is not a module applies `maven-central-portal` there itself, instead of this plugin.
 */
abstract class JavaLibPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JCommonPlugin::class.java)
        target.plugins.apply(JavaLibraryPlugin::class.java)
        target.plugins.apply(MavenPublicationPlugin::class.java)
        if (target.path == ":") {
            target.plugins.apply(MavenCentralPortalPlugin::class.java)
        }
    }
}
