package dev.siroshun.gradle.plugins.plugin.jar

import com.github.jengelman.gradle.plugins.shadow.ShadowPlugin
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import dev.siroshun.gradle.plugins.jcommon.JCommonPlugin
import dev.siroshun.gradle.plugins.jcommon.JdkExtension
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.bundling.Jar
import org.gradle.language.jvm.tasks.ProcessResources

/**
 * What a server plugin needs whatever the platform: `jcommon`, a descriptor with the project version in it, and a
 * jar that bundles the `implementation` dependencies. The platform plugins call [apply] and add their own API.
 */
object PluginJar {

    const val PAPER_REPOSITORY = "https://repo.papermc.io/repository/maven-public/"
    private val PAPER_REPOSITORY_GROUPS = listOf("io.papermc", "com.velocitypowered", "net.kyori", "com.mojang", "net.md-5")

    /**
     * @param defaultRelease `jdk.release` unless the project sets it: the Java version the platform's API needs
     * @param descriptorFile the descriptor in the resources
     * @param jarName the plugin jar, without `.jar`
     * @param minecraftVersion replaces `${minecraftVersion}` in the descriptor, when there is one
     */
    fun apply(
        target: Project,
        defaultRelease: Int,
        descriptorFile: Provider<String>,
        jarName: Property<String>,
        minecraftVersion: Provider<String>,
        descriptorHint: String,
    ) {
        target.plugins.apply(JCommonPlugin::class.java)
        target.plugins.apply(ShadowPlugin::class.java)
        target.extensions.getByType(JdkExtension::class.java).release.convention(defaultRelease)
        jarName.convention(target.provider { "${target.name}-${target.version}" })
        target.repositories.maven {
            setUrl(PAPER_REPOSITORY)
            // Only what PaperMC hosts, and what its POMs need that Maven Central lacks (brigadier, bungeecord-chat) or import (the adventure BOM): everything else comes from the project's own repositories.
            content { PAPER_REPOSITORY_GROUPS.forEach { includeGroupAndSubgroups(it) } }
        }

        val version = target.provider { target.version.toString() }
        val resources = target.tasks.named("processResources", ProcessResources::class.java) {
            inputs.property("projectVersion", version)
            inputs.property("minecraftVersion", minecraftVersion.orElse(""))
            inputs.property("descriptorFile", descriptorFile)
            filteringCharset = "UTF-8"
            eachFile {
                if (path == descriptorFile.get()) {
                    // A placeholder without a value fails the build here, naming it.
                    val values = listOfNotNull("projectVersion" to version.get(), minecraftVersion.orNull?.let { "minecraftVersion" to it })
                    expand(values.toMap()) { escapeBackslash.set(true) }
                }
            }
        }

        // The plugin jar is the shadow jar; a plain jar next to it would only be mistaken for it.
        // The shadow jar inherits this manifest; Implementation-Version is what Package.getImplementationVersion reads.
        target.tasks.named("jar", Jar::class.java) {
            enabled = false
            manifest.attributes(mapOf("Implementation-Version" to version))
        }
        val shadowJar = target.tasks.named("shadowJar", ShadowJar::class.java) { archiveFileName.set(jarName.map { "$it.jar" }) }

        // The jars of the modules are also collected in the build/libs next to settings.gradle.kts, where a CI run picks them up.
        if (target.path != ":") {
            val copy = target.tasks.register("copyPluginJarToRoot", Copy::class.java) {
                description = "Copies the plugin jar to the root project's build/libs."
                from(shadowJar.flatMap { it.archiveFile })
                into(target.layout.settingsDirectory.dir("build/libs"))
            }
            target.tasks.named("assemble") { dependsOn(copy) }
            target.tasks.named("clean", Delete::class.java) {
                delete(jarName.map { target.layout.settingsDirectory.file("build/libs/$it.jar") })
            }
        }

        val verify = target.tasks.register("verifyPluginDescriptor", VerifyPluginDescriptor::class.java) {
            group = "verification"
            description = "Checks that the plugin descriptor is in the plugin jar."
            descriptorName.set(descriptorFile)
            hint.set(descriptorHint)
            pluginJar.set(shadowJar.flatMap { it.archiveFile })
        }
        target.tasks.named("check") { dependsOn(verify) }
    }

    /** The one version a catalog entry fixes (required, strict or preferred), or a message that says how to fix the entry. */
    fun fixedVersion(dependency: MinimalExternalModuleDependency, what: String): String {
        val constraint = dependency.versionConstraint
        return listOf(constraint.requiredVersion, constraint.strictVersion, constraint.preferredVersion)
            .firstOrNull { it.isNotEmpty() } ?: throw GradleException(
            "Invalid $what version\n  $dependency has no fixed version.\n" +
                "  Possible solution: give the catalog entry one version (version = \"...\")."
        )
    }
}
