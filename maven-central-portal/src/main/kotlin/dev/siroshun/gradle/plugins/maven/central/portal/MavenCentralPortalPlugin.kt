package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import dev.siroshun.gradle.plugins.maven.publication.MavenPublicationPlugin
import org.gradle.api.tasks.bundling.Zip
import java.time.Duration

/**
 * Uploads what `maven-publication` staged to the Maven Central Portal.
 *
 * - `bundleForCentral` zips the `centralStaging` of the modules, after `verifyCentralBundle` has checked what
 *   Central's validation would reject (missing jars, unsigned files)
 * - `uploadToMavenCentralPortal` uploads the bundle and waits for the Portal's validation. It refuses snapshots,
 *   and runs only with `-Prelease` or in CI
 *
 * Credentials are Gradle properties: `mavenCentralPortal.username`, `mavenCentralPortal.password` and optionally
 * `mavenCentralPortal.publishingType` (`AUTOMATIC` or `USER_MANAGED`).
 */
abstract class MavenCentralPortalPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        val extension = target.extensions.create("centralPortal", CentralPortalExtension::class.java)
        val modules = target.configurations.dependencyScope(MODULES)
        val staging = target.configurations.resolvable("centralStagingDirectories") {
            extendsFrom(modules.get())
            attributes.attribute(MavenPublicationPlugin.STAGING_ATTRIBUTE, "maven-repository")
        }

        // A single-module repository: the project that applies this plugin is the module, unless modules(...) says otherwise.
        target.pluginManager.withPlugin(PUBLICATION_PLUGIN) {
            modules.get().dependencies.addLater(
                target.provider { if (extension.declared) null else target.dependencies.project(mapOf("path" to target.path)) }
            )
        }

        val verify = target.tasks.register("verifyCentralBundle", VerifyCentralBundle::class.java) {
            group = "verification"
            description = "Checks that the staged files are what Maven Central accepts (complete and signed)."
            // Lenient: a listed module that does not publish is reported by name of the problem, not as a variant mismatch.
            stagingDirectories.from(staging.map { it.incoming.artifactView { lenient(true) }.files })
            declaredModules.set(target.provider { modules.get().dependencies.size })
        }
        val version = target.providers.provider { target.version.toString() }
        val bundle = target.tasks.register("bundleForCentral", Zip::class.java) {
            group = "publishing"
            description = "Zips the staged modules into the bundle for the Central Portal."
            dependsOn(verify)
            from(staging)
            destinationDirectory.set(target.layout.buildDirectory.dir("central"))
            archiveFileName.set("${target.name}-central-bundle.zip")
            isReproducibleFileOrder = true
            isPreserveFileTimestamps = false
        }

        val release = target.providers.gradleProperty("release")
        val ci = target.providers.environmentVariable("CI")
        // Before the bundle is verified and zipped. (The modules' own build tasks are in other projects and
        // cannot be ordered from here, so they may run first.)
        val allowed = target.tasks.register("checkUploadAllowed") {
            group = "verification"
            description = "Fails unless this is a release build (-Prelease or CI) of a non-snapshot version."
            doLast {
                if (version.get().endsWith("-SNAPSHOT")) {
                    throw GradleException(
                        "Snapshots cannot be uploaded to the Central Portal\n" +
                            "  The version is ${version.get()}.\n" +
                            "  Possible solution: release a version without -SNAPSHOT."
                    )
                }
                val isRelease = when (val value = release.orNull) {
                    null -> false
                    "", "true" -> true
                    "false" -> false
                    else -> throw GradleException(
                        "Unknown value of -Prelease\n  It is \"$value\".\n  Possible solution: use -Prelease (or -Prelease=true)."
                    )
                }
                if (!isRelease && ci.orNull != "true") {
                    throw GradleException(
                        "Uploading to the Central Portal needs an explicit release\n" +
                            "  This is neither a CI build nor run with -Prelease.\n" +
                            "  Possible solution: run it with -Prelease."
                    )
                }
            }
        }
        verify.configure { mustRunAfter(allowed) }
        target.tasks.register("uploadToMavenCentralPortal", UploadToCentralPortal::class.java) {
            group = "publishing"
            description = "Uploads the bundle to the Central Portal (release builds only)."
            dependsOn(allowed)
            this.bundle.set(bundle.flatMap { it.archiveFile })
            baseUrl.set(target.providers.gradleProperty("mavenCentralPortal.url").orElse("https://central.sonatype.com"))
            username.set(target.providers.gradleProperty("mavenCentralPortal.username"))
            password.set(target.providers.gradleProperty("mavenCentralPortal.password"))
            publishingType.set(target.providers.gradleProperty("mavenCentralPortal.publishingType"))
            pollInterval.convention(Duration.ofSeconds(5))
            validationTimeout.convention(Duration.ofMinutes(10))
        }
    }

    companion object {
        const val MODULES = "centralModules"
        const val PUBLICATION_PLUGIN = "dev.siroshun.gradle.plugins.maven-publication"
    }
}
