package dev.siroshun.gradle.plugins.paper.plugin

/** Derives the Minecraft version from the version of the Paper API. */
internal object MinecraftVersion {

    /** `26.3.build.273-stable` is `26.3`, and `1.21.4-R0.1-SNAPSHOT` is `1.21.4`. */
    fun of(paperApiVersion: String): String =
        paperApiVersion.substringBefore(".build").substringBefore("-R")
}
