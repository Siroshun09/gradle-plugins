package dev.siroshun.gradle.plugins.maven.publication

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.Directory
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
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
            val verify = target.tasks.register("verifyPublication", VerifyPublication::class.java) {
                group = "verification"
                description = "Checks that the POM has what Maven Central requires."
                projectDescription.set(extension.description)
                githubRepository.set(target.provider { extension.githubRepository })
                licenses.set(target.provider { extension.licenses.toList() })
                developers.set(target.provider { extension.developers.toList() })
            }
            target.tasks.named("check") { dependsOn(verify) }
            if (target.state.executed) {
                publishJava(target, extension, publishing, stagingDir, verify)
            } else {
                target.afterEvaluate { publishJava(this, extension, publishing, stagingDir, verify) }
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
    ) {
        project.run {
            // Only a complete POM is staged, and into an empty directory: not next to the leftovers of an earlier
            // version. (The directory is emptied after the verification, so a failed check keeps the last staging.)
            // This is the one publication of this plugin, not e.g. the marker publications of java-gradle-plugin.
            tasks.withType(PublishToMavenRepository::class.java).configureEach {
                if (name == STAGING_TASK) {
                    dependsOn(verify)
                    doFirst { stagingDir.get().asFile.deleteRecursively() }
                }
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
                    extension.githubRepository?.let { repo ->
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
                        extension.licenses.distinct().forEach { l -> license { name.set(l.name); url.set(l.url) } }
                    }
                    developers {
                        extension.developers.forEach { d -> developer { id.set(d.id); name.set(d.name) } }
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
        val publishToStaging = tasks.named(STAGING_TASK)
        configurations.consumable(STAGING_CONFIGURATION) {
            attributes.attribute(STAGING_ATTRIBUTE, "maven-repository")
            outgoing.artifact(stagingDir) { builtBy(publishToStaging) }
        }
    }

    companion object {
        const val PUBLICATION = "maven"
        const val STAGING_REPOSITORY = "staging"
        const val STAGING_TASK = "publishMavenPublicationToStagingRepository"
        const val STAGING_CONFIGURATION = "centralStaging"
        val STAGING_ATTRIBUTE: Attribute<String> = Attribute.of("dev.siroshun.gradle.plugins.publication", String::class.java)
    }
}
