package dev.siroshun.gradle.plugins.paper.plugin

import com.github.jengelman.gradle.plugins.shadow.ShadowPlugin
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import dev.siroshun.gradle.plugins.jcommon.JCommonPlugin
import dev.siroshun.gradle.plugins.jcommon.JdkExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.bundling.Jar
import org.gradle.language.jvm.tasks.ProcessResources

/**
 * A Paper / Folia plugin: `jcommon`, the Paper API, the descriptor with the project version in it, and a jar that
 * bundles the `implementation` dependencies.
 *
 * `paperweight-userdev` and `run-paper` are applied by the repository; they are not touched here.
 */
abstract class PaperPluginPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JCommonPlugin::class.java)
        target.plugins.apply(ShadowPlugin::class.java)
        target.extensions.getByType(JdkExtension::class.java).release.convention(DEFAULT_RELEASE)
        val extension = target.extensions.create("paperPlugin", PaperPluginExtension::class.java)
        extension.descriptorFile.convention("plugin.yml")
        extension.jarName.convention(target.provider { "${target.name}-${target.version}" })
        target.repositories.maven { setUrl(PAPER_REPOSITORY) }

        val version = target.provider { target.version.toString() }
        val resources = target.tasks.named("processResources", ProcessResources::class.java) {
            inputs.property("projectVersion", version)
            inputs.property("minecraftVersion", extension.minecraftVersion.orElse(""))
            inputs.property("descriptorFile", extension.descriptorFile)
            filteringCharset = "UTF-8"
            val descriptor = extension.descriptorFile
            val minecraft = extension.minecraftVersion
            eachFile {
                if (path == descriptor.get()) {
                    // A placeholder without a value fails the build here, naming it.
                    expand(listOfNotNull("projectVersion" to version.get(), minecraft.orNull?.let { "minecraftVersion" to it }).toMap()) { escapeBackslash.set(true) }
                }
            }
        }

        // The plugin jar is the shadow jar and has the plain name, so the plain jar steps aside.
        target.tasks.named("jar", Jar::class.java) { archiveClassifier.set("plain") }
        target.tasks.named("shadowJar", ShadowJar::class.java) {
            archiveFileName.set(extension.jarName.map { "$it.jar" })
        }

        val verify = target.tasks.register("verifyPluginDescriptor", VerifyPluginDescriptor::class.java) {
            group = "verification"
            description = "Checks that the plugin descriptor is in the resources and has no placeholder left."
            descriptorName.set(extension.descriptorFile)
            dependsOn(resources)
            resourcesDirectory.set(target.layout.dir(resources.map { it.destinationDir }))
        }
        target.tasks.named("check") { dependsOn(verify) }
    }

    companion object {
        const val DEFAULT_RELEASE = 25
        const val PAPER_REPOSITORY = "https://repo.papermc.io/repository/maven-public/"
    }
}
