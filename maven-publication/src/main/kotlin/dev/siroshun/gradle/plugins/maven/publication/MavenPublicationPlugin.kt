package dev.siroshun.gradle.plugins.maven.publication

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.Directory
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.plugins.MavenPublishPlugin
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.plugins.signing.SigningExtension
import org.gradle.plugins.signing.SigningPlugin

/**
 * Publishes a Java project: the jar with its sources and javadoc jars, a POM that Maven Central accepts, and
 * signatures when `signing.gnupg.keyName` is set. Everything goes to `build/publication/staging`, which the
 * [STAGING_CONFIGURATION] configuration exposes to other projects (the Central bundle is made from it).
 */
abstract class MavenPublicationPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        val extension = target.extensions.create("publication", PublicationExtension::class.java)
        target.plugins.apply(MavenPublishPlugin::class.java)
        target.plugins.apply(SigningPlugin::class.java)

        val stagingDir = target.layout.buildDirectory.dir("publication/staging")
        val publishing = target.extensions.getByType(PublishingExtension::class.java)
        publishing.repositories.maven {
            name = STAGING_REPOSITORY
            setUrl(stagingDir)
        }
        // A project without the Java plugin (an aggregator root) has nothing to publish: it is left alone.
        target.pluginManager.withPlugin("java") {
            // The staging directory holds exactly the publications being made, not the leftovers of an earlier version.
            val cleanStaging = target.tasks.register("cleanStaging", Delete::class.java) { delete(stagingDir) }
            val verify = target.tasks.register("verifyPublication", VerifyPublication::class.java) {
                group = "verification"
                description = "Checks that the POM has what Maven Central requires."
                projectDescription.set(extension.description)
                githubRepository.set(extension.githubRepository)
                licenses.set(extension.licenses)
                developers.set(extension.developers)
            }
            // Verify first: a failing check must not cost the last good staging directory.
            cleanStaging.configure { mustRunAfter(verify) }
            target.tasks.named("check") { dependsOn(verify) }
            if (target.state.executed) {
                publishJava(target, extension, publishing, stagingDir, verify, cleanStaging)
            } else {
                target.afterEvaluate { publishJava(this, extension, publishing, stagingDir, verify, cleanStaging) }
            }
        }
    }

    // afterEvaluate: the POM's licenses and developers are lists that MavenPom takes as plain values, not providers.
    private fun publishJava(
        project: Project,
        extension: PublicationExtension,
        publishing: PublishingExtension,
        stagingDir: Provider<Directory>,
        verify: TaskProvider<VerifyPublication>,
        cleanStaging: TaskProvider<Delete>,
    ) {
        project.run {
            // Only a complete POM, on a clean directory, is staged. This is the one publication of this plugin
            // (not e.g. the marker publications of java-gradle-plugin).
            tasks.withType(PublishToMavenRepository::class.java).configureEach {
                if (name == stagingTaskName()) dependsOn(verify, cleanStaging)
            }
            extensions.getByType(JavaPluginExtension::class.java).apply {
                withSourcesJar()
                withJavadocJar()
            }
            val publication = publishing.publications.create(PUBLICATION, MavenPublication::class.java) {
                from(components.getByName("java"))
                pom {
                    name.set(project.name)
                    extension.description.orNull?.let { description.set(it) }
                    extension.githubRepository.orNull?.let { repo ->
                        url.set("https://github.com/$repo")
                        scm {
                            connection.set("scm:git:https://github.com/$repo.git")
                            developerConnection.set("scm:git@github.com:$repo.git")
                            url.set("https://github.com/$repo")
                        }
                        issueManagement {
                            system.set("GitHub Issues")
                            url.set("https://github.com/$repo/issues")
                        }
                    }
                    licenses {
                        extension.licenses.get().distinct().forEach { l -> license { name.set(l.name); url.set(l.url) } }
                    }
                    developers {
                        extension.developers.get().forEach { d -> developer { id.set(d.id); name.set(d.name) } }
                    }
                }
            }
            configureSigning(publication)
            exposeStaging(stagingDir)
        }
    }

    private fun Project.configureSigning(publication: MavenPublication) {
        val signing = extensions.getByType(SigningExtension::class.java)
        // Without a key (a developer's machine) the artifacts stay unsigned; the Central bundle refuses them later.
        if (providers.gradleProperty("signing.gnupg.keyName").isPresent) {
            signing.useGpgCmd()
            signing.isRequired = true
        } else {
            signing.isRequired = false
        }
        signing.sign(publication)
    }

    private fun Project.exposeStaging(stagingDir: Provider<Directory>) {
        val publishToStaging = tasks.named(stagingTaskName())
        configurations.consumable(STAGING_CONFIGURATION) {
            attributes.attribute(STAGING_ATTRIBUTE, "maven-repository")
            outgoing.artifact(stagingDir) { builtBy(publishToStaging) }
        }
    }

    private fun stagingTaskName() = "publish${PUBLICATION.capitalize()}PublicationTo${STAGING_REPOSITORY.capitalize()}Repository"

    private fun String.capitalize() = replaceFirstChar { it.uppercase() }

    companion object {
        const val PUBLICATION = "maven"
        const val STAGING_REPOSITORY = "staging"
        const val STAGING_CONFIGURATION = "centralStaging"
        val STAGING_ATTRIBUTE: Attribute<String> = Attribute.of("dev.siroshun.gradle.plugins.publication", String::class.java)
    }
}
