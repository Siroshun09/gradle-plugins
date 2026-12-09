package dev.siroshun.gradle.plugins.maven.repository

import dev.siroshun.gradle.plugins.maven.publication.MavenPublicationPlugin
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Copy

/**
 * Collects what `maven-publication` staged into one directory that is a Maven repository (for example the
 * source of a static site that serves it).
 *
 * `copyToMavenRepository` copies the `centralStaging` of the modules listed in `mavenRepository { modules(...) }`
 * into `mavenRepository.directory`. Earlier versions already there are kept (and listed in `maven-metadata.xml`);
 * a version that is collected again is replaced as a whole.
 */
abstract class MavenRepositoryPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        val extension = target.extensions.create("mavenRepository", MavenRepositoryExtension::class.java)
        val modules = target.configurations.dependencyScope(MODULES)
        val staging = target.configurations.resolvable("mavenRepositoryStagingDirectories") {
            extendsFrom(modules.get())
            attributes.attribute(MavenPublicationPlugin.STAGING_ATTRIBUTE, "maven-repository")
        }

        // Lenient: a listed module that does not publish is reported by the check, not as a variant mismatch.
        val stagedFiles = staging.map { it.incoming.artifactView { lenient(true) }.files }
        // A Copy without sources is skipped, so the checks are a task of their own.
        val declared = target.provider { extension.declaredCount }
        val check = target.tasks.register("checkMavenRepository") {
            group = "verification"
            description = "Checks that modules and a directory are set in mavenRepository, and that the modules publish."
            val directory = extension.directory
            doLast {
                if (declared.get() == 0) {
                    throw GradleException(
                        "No modules are collected\n  mavenRepository { modules(...) } was not called.\n" +
                            "  Possible solution: list the projects that apply maven-publication, e.g. modules(\":api\")."
                    )
                }
                if (!directory.isPresent) {
                    throw GradleException(
                        "No directory to collect into\n  mavenRepository.directory is not set.\n" +
                            "  Possible solution: set it, e.g. directory = layout.projectDirectory.dir(\"repository\")."
                    )
                }
                val publishing = stagedFiles.get().files.size
                if (publishing != declared.get()) {
                    throw GradleException(
                        "${declared.get()} modules are listed, but only $publishing publish.\n" +
                            "  Possible solution: apply maven-publication to every listed module (or remove it from modules(...))."
                    )
                }
            }
        }
        target.tasks.register("copyToMavenRepository", Copy::class.java) {
            group = "publishing"
            description = "Copies the staged modules into the Maven repository directory."
            dependsOn(check)
            // A publishing task: it always runs, so what was changed in the directory since the last run is put right too.
            outputs.upToDateWhen { false }
            from(stagedFiles)
            into(extension.directory)
            val directory = extension.directory
            // The files of a version are replaced as a set (no signature of an earlier run stays next to a new jar), and
            // the version indexes list the versions that were already there too.
            doFirst { RepositoryFiles.deleteVersions(directory.get().asFile, RepositoryFiles.stagedVersions(stagedFiles.get().files)) }
            doLast { RepositoryFiles.writeVersionIndexes(directory.get().asFile, RepositoryFiles.stagedVersions(stagedFiles.get().files)) }
        }
    }

    companion object {
        const val MODULES = "mavenRepositoryModules"
    }
}
