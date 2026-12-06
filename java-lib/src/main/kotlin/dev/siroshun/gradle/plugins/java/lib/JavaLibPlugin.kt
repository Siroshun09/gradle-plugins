package dev.siroshun.gradle.plugins.java.lib

import dev.siroshun.gradle.plugins.jcommon.JCommonPlugin
import dev.siroshun.gradle.plugins.maven.central.portal.MavenCentralPortalPlugin
import dev.siroshun.gradle.plugins.maven.publication.MavenPublicationPlugin
import dev.siroshun.gradle.plugins.jcommon.Describe
import dev.siroshun.gradle.plugins.maven.publication.PublicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaLibraryPlugin

/**
 * A Java library: the base, the `api` / `compileOnlyApi` configurations and `publication { }`.
 *
 * Uploading is a concern of the repository, so `maven-central-portal` is applied to the root project only.
 */
abstract class JavaLibPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JCommonPlugin::class.java)
        target.plugins.apply(JavaLibraryPlugin::class.java)
        target.plugins.apply(MavenPublicationPlugin::class.java)
        val publication = target.extensions.getByType(PublicationExtension::class.java)
        target.tasks.named("describe", Describe::class.java) {
            type.set("java-lib")
            facts.add(publication.githubRepository.map { "publishes to Maven Central: https://github.com/$it" }
                .orElse("publishes to Maven Central: not configured (publication { })"))
        }
        if (target.path == ":") {
            target.plugins.apply(MavenCentralPortalPlugin::class.java)
        }
    }
}
