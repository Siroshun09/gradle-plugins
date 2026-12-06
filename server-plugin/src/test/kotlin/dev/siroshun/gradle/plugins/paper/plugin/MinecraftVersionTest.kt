package dev.siroshun.gradle.plugins.paper.plugin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MinecraftVersionTest {

    @Test
    fun `the calendar style version`() = assertEquals("26.3", MinecraftVersion.of("26.3.build.273-stable"))

    @Test
    fun `the release style version`() = assertEquals("1.21.4", MinecraftVersion.of("1.21.4-R0.1-SNAPSHOT"))

    @Test
    fun `anything else is kept`() = assertEquals("1.21", MinecraftVersion.of("1.21"))
}
