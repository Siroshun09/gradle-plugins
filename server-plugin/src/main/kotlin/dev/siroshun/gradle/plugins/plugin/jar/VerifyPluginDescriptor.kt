package dev.siroshun.gradle.plugins.plugin.jar

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import java.util.zip.ZipFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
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

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val pluginJar: RegularFileProperty

    @TaskAction
    fun verify() {
        val name = descriptorName.get()
        val present = ZipFile(pluginJar.get().asFile).use { it.getEntry(name) != null }
        if (!present) {
            throw GradleException(
                "Invalid plugin descriptor\n  $name is not in the plugin jar.\n" +
                    "  Possible solution: add it to src/main/resources (or generate it into the jar)${hint.get()}."
            )
        }
    }
}
