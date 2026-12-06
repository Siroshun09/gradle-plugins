package dev.siroshun.gradle.plugins.paper.plugin

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** A jar without its descriptor, or with `${...}` left in it, is a plugin the server refuses to load. */
@DisableCachingByDefault(because = "Reads a few files")
abstract class VerifyPluginDescriptor : DefaultTask() {

    @get:Input
    abstract val descriptorName: Property<String>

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
                    "  Possible solution: add it, or use paperDescriptor() / bukkitDescriptor() in paperPlugin { } to pick the one you have."
            )
        }
        val left = file.readLines().withIndex().filter { "\${" in it.value }
        if (left.isNotEmpty()) {
            throw GradleException(
                "Invalid plugin descriptor\n  $name still has placeholders:\n" +
                    left.joinToString("\n") { "    line ${it.index + 1}: ${it.value.trim()}" } +
                    "\n  Possible solution: only \${projectVersion} and \${minecraftVersion} are replaced."
            )
        }
    }
}
