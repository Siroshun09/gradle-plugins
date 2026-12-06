package dev.siroshun.gradle.plugins.plugin.jar

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** A jar without its descriptor is a plugin the server refuses to load. */
@DisableCachingByDefault(because = "Reads a few files")
abstract class VerifyPluginDescriptor : DefaultTask() {

    @get:Input
    abstract val descriptorName: Property<String>

    /** What to do when the descriptor is missing; it depends on the platform. */
    @get:Input
    abstract val hint: Property<String>

    // Not an input: the directory does not exist when the project has no resources, which is what this reports.
    @get:Internal
    abstract val resourcesDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        val name = descriptorName.get()
        val file = resourcesDirectory.get().file(name).asFile
        if (!file.isFile) {
            throw GradleException(
                "Invalid plugin descriptor\n  $name is not in src/main/resources.\n" +
                    "  Possible solution: add it${hint.get()}."
            )
        }
    }
}
