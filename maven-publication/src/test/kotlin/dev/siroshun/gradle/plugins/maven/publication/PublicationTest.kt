package dev.siroshun.gradle.plugins.maven.publication

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** What a user gets from `publication { }`: the files Maven Central expects, and a clear failure when the POM is incomplete. */
class PublicationTest {

    @TempDir
    lateinit var dir: Path

    companion object {
        @JvmStatic
        fun versions(): List<String> = GradleVersions.all()

        @JvmStatic
        fun matrix(): List<Arguments> =
            versions().flatMap { v -> BuildMode.entries.map { m -> Arguments.of(v, m) } }
    }

    private fun project(publication: String, version: String = "1.2.3"): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
        .file(
            "build.gradle.kts",
            """
            plugins {
                `java-library`
                id("dev.siroshun.gradle.plugins.maven-publication")
            }
            group = "com.example"
            version = "$version"
            $publication
            """.trimIndent(),
        )
        .file("src/main/java/Greeter.java", "/** Greets. */\npublic class Greeter {}\n")

    private val complete = """
        publication {
            description = "Greets people."
            github("example/sample")
            apache2()
            developer("someone")
        }
    """.trimIndent()

    private fun staged(version: String = "1.2.3"): Path = dir.resolve("build/publication/staging/com/example/sample/$version")

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `publishing writes the artifacts Maven Central expects`(version: String, mode: BuildMode) {
        Builds.run(project(complete), version, mode, "-q", "publishAllPublicationsToStagingRepository")

        val files = Files.list(staged()).use { s -> s.map { it.name }.toList() }
        listOf("sample-1.2.3.jar", "sample-1.2.3-sources.jar", "sample-1.2.3-javadoc.jar", "sample-1.2.3.pom")
            .forEach { assertTrue(it in files, "$it is missing from $files") }
        // Without a signing key the artifacts stay unsigned.
        assertTrue(files.none { it.endsWith(".asc") }, files.toString())

        val pom = staged().resolve("sample-1.2.3.pom").readText()
        listOf(
            "<name>sample</name>",
            "<description>Greets people.</description>",
            "<url>https://github.com/example/sample</url>",
            "<name>Apache License, Version 2.0</name>",
            "<connection>scm:git:https://github.com/example/sample.git</connection>",
            "<id>someone</id>",
        ).forEach { assertTrue(pom.contains(it), "$it is missing from the POM:\n$pom") }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the staging directory holds only the publication being made`(version: String) {
        val old = staged("1.2.2").also { Files.createDirectories(it) }
        Files.writeString(old.resolve("leftover.txt"), "x")

        Builds.run(project(complete), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")

        assertFalse(old.exists(), "an older version was left in the staging directory")
        assertTrue(staged().exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `an incomplete POM fails check and says how to fix each problem`(version: String) {
        val outcome = Builds.runAndFail(project(""), version, BuildMode.PLAIN, "-q", "check")
        val output = outcome.output()
        listOf(
            "description is not set.",
            "publication { description = \"...\" }",
            "publication { github(\"owner/name\") }",
            "publication { apache2() }",
            "publication { developer(\"name\") }",
        ).forEach { assertTrue(output.contains(it), "$it is missing:\n$output") }
        assertEquals(1, output.lines().count { it.contains("Invalid publication") }, output)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a complete POM passes check`(version: String) {
        Builds.run(project(complete), version, BuildMode.PLAIN, "-q", "verifyPublication").assertMaxLines(0)
    }
}
