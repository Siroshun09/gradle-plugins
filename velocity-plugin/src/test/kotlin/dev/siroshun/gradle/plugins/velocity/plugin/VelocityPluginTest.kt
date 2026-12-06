package dev.siroshun.gradle.plugins.velocity.plugin

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import dev.siroshun.gradle.plugins.testkit.StubRepository
import java.nio.file.Path
import java.util.zip.ZipFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** A Velocity plugin as a user writes it. Velocity itself is a stub in a local repository. */
class VelocityPluginTest {

    @TempDir
    lateinit var dir: Path

    companion object {
        @JvmStatic
        fun versions(): List<String> = GradleVersions.all()

        @JvmStatic
        fun matrix(): List<Arguments> =
            GradleVersions.all().flatMap { v -> BuildMode.entries.map { m -> Arguments.of(v, m) } }
    }

    private fun plugin(): SampleProject {
        val repo = dir.resolve("stub-repo")
        StubRepository.add(repo, "com.velocitypowered", "velocity-api", "0.0-test", "com/velocitypowered/Marker.txt")
        StubRepository.add(repo, "org.example", "lib", "1.0", "org/example/LibMarker.txt")
        return SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "build.gradle.kts",
                """
                plugins { id("dev.siroshun.gradle.plugins.velocity-plugin") }
                version = "1.2.3"
                jdk { release = ${Runtime.version().feature()} }
                repositories {
                    maven(uri("${repo.toUri()}"))
                    mavenCentral()
                }
                velocityPlugin { velocity("com.velocitypowered:velocity-api:0.0-test") }
                dependencies { implementation("org.example:lib:1.0") }
                """.trimIndent(),
            )
            .file("src/main/resources/velocity-plugin.json", "{\"id\": \"sample\", \"version\": \"\${projectVersion}\"}\n")
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `the plugin jar has the descriptor filled in and the dependencies, but not Velocity`(version: String, mode: BuildMode) {
        Builds.run(plugin(), version, mode, "-q", "build")
        ZipFile(dir.resolve("build/libs/sample-1.2.3.jar").toFile()).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue("org/example/LibMarker.txt" in names, names.toString())
            assertTrue("com/velocitypowered/Marker.txt" !in names, names.toString())
            assertEquals("{\"id\": \"sample\", \"version\": \"1.2.3\"}\n", zip.getInputStream(zip.getEntry("velocity-plugin.json")).readBytes().decodeToString())
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the jar name can be set and a missing descriptor is reported`(version: String) {
        val project = plugin().file(
            "build.gradle.kts",
            dir.resolve("build.gradle.kts").toFile().readText() + "\nvelocityPlugin { jarName = \"Sample-custom\" }\n",
        )
        Builds.run(project, version, BuildMode.PLAIN, "-q", "shadowJar")
        assertTrue(java.nio.file.Files.exists(dir.resolve("build/libs/Sample-custom.jar")))
        java.nio.file.Files.delete(dir.resolve("src/main/resources/velocity-plugin.json"))
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "verifyPluginDescriptor")
        assertTrue("velocity-plugin.json is not in src/main/resources" in outcome.output(), outcome.output())
    }
}
