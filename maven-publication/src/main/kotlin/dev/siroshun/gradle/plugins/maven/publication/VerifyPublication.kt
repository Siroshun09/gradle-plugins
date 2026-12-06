package dev.siroshun.gradle.plugins.maven.publication

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Checks that the POM has what Maven Central requires, before anything is uploaded. */
@DisableCachingByDefault(because = "Only checks its inputs")
abstract class VerifyPublication : DefaultTask() {

    @get:Input
    @get:Optional
    abstract val projectDescription: Property<String>

    @get:Input
    @get:Optional
    abstract val githubRepository: Property<String>

    @get:Input
    abstract val licenses: ListProperty<License>

    @get:Input
    abstract val developers: ListProperty<Developer>

    @TaskAction
    fun verify() {
        val problems = buildList {
            if (projectDescription.orNull.isNullOrBlank()) add("description is not set." to "publication { description = \"...\" }")
            val repository = githubRepository.orNull
            if (repository == null) {
                add("the repository is not set." to "publication { github(\"owner/name\") }")
            } else if (!OWNER_NAME.matches(repository)) {
                add("the repository \"$repository\" is not owner/name." to "publication { github(\"owner/name\") }")
            }
            val licenseCall = "publication { apache2() } (or mit(), gplV3(), license(name, url))"
            if (licenses.get().isEmpty()) add("no license is set." to licenseCall)
            if (licenses.get().any { it.name.isBlank() || !it.url.startsWith("http") }) add("a license has no name or no http(s) url." to licenseCall)
            if (developers.get().isEmpty()) add("no developer is set." to "publication { developer(\"name\") }")
            if (developers.get().any { it.id.isBlank() }) add("a developer has no id." to "publication { developer(\"name\") }")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Invalid publication (Maven Central requires these in the POM)\n" +
                    problems.joinToString("\n") { (problem, fix) -> "  $problem\n  Possible solution: use $fix" }
            )
        }
    }

    private companion object {
        val OWNER_NAME = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
    }
}
