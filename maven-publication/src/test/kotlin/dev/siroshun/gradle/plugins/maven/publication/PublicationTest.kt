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
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Assumptions.assumeTrue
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
    fun `publishing to staging needs a complete POM and stages nothing otherwise`(version: String) {
        val outcome = Builds.runAndFail(project(""), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")
        assertTrue(outcome.output().contains("Invalid publication"), outcome.output())
        assertFalse(dir.resolve("build/publication/staging").exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a blank description and a repository that is not owner-name are rejected`(version: String) {
        val publication = "publication { description = \" \"; github(\"Siroshun09\"); apache2(); developer(\"x\") }"
        val output = Builds.runAndFail(project(publication), version, BuildMode.PLAIN, "-q", "verifyPublication").output()
        assertTrue(output.contains("description is not set."), output)
        assertTrue(output.contains("the repository \"Siroshun09\" is not owner/name."), output)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a project without the java plugin is left alone`(version: String) {
        val project = SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"root\"\n")
            .file("build.gradle.kts", "plugins { base; id(\"dev.siroshun.gradle.plugins.maven-publication\") }\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "check").assertMaxLines(0)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a developer can have a name different from the id`(version: String) {
        val publication = complete.replace("developer(\"someone\")", "developer(\"someone\", \"Some One\")")
        Builds.run(project(publication), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")
        val pom = staged().resolve("sample-1.2.3.pom").readText()
        assertTrue(pom.contains("<id>someone</id>") && pom.contains("<name>Some One</name>"), pom)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a complete POM passes check`(version: String) {
        Builds.run(project(complete), version, BuildMode.PLAIN, "-q", "verifyPublication").assertMaxLines(0)
    }

    private fun gpg(home: Path, vararg args: String): Int =
        ProcessBuilder(listOf("gpg", "--homedir", home.toString(), "--batch") + args)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor()

    // A throwaway key made for the test, in a temporary GnuPG home: nothing of the machine's keys is touched.
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `a configured key signs every artifact with a signature that verifies`(version: String, mode: BuildMode) {
        val home = Files.createTempDirectory("gnupg")
        try {
            home.toFile().setReadable(false, false); home.toFile().setReadable(true, true)
            home.toFile().setWritable(false, false); home.toFile().setWritable(true, true)
            home.toFile().setExecutable(false, false); home.toFile().setExecutable(true, true)
            val generated = try {
                gpg(home, "--pinentry-mode", "loopback", "--passphrase", "", "--quick-gen-key", "test@example.invalid", "default", "default", "never")
            } catch (e: java.io.IOException) {
                -1
            }
            // Skipped only when gpg is not installed; if it is installed, failing to make a key is a failure.
            if (generated == -1 && System.getenv("GITHUB_ACTIONS") == "true") {
                fail<Unit>("gpg is not installed, but the signing of the artifacts must be verified on GitHub Actions")
            }
            assumeTrue(generated != -1, "gpg is not installed here")
            assertEquals(0, generated, "gpg could not generate a throwaway key")

            Builds.run(
                project(complete), version, mode, "-q", "publishAllPublicationsToStagingRepository",
                "-Psigning.gnupg.keyName=test@example.invalid", "-Psigning.gnupg.homeDir=$home", "-Psigning.gnupg.passphrase=",
            )

            listOf("jar", "-sources.jar", "-javadoc.jar", "pom").forEach { suffix ->
                val name = if (suffix.startsWith("-")) "sample-1.2.3$suffix" else "sample-1.2.3.$suffix"
                val signature = staged().resolve("$name.asc")
                assertTrue(signature.exists(), "$name is not signed")
                assertEquals(0, gpg(home, "--verify", signature.toString(), staged().resolve(name).toString()), "$name.asc does not verify")
            }
        } finally {
            try { ProcessBuilder("gpgconf", "--homedir", home.toString(), "--kill", "gpg-agent").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() } catch (e: java.io.IOException) { }
            home.toFile().deleteRecursively()
        }
    }

    // The contract the Central bundle relies on: another project can ask for the staging directory and gets
    // it after the publish task has run.
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `another project can collect the staging directory through centralStaging`(version: String, mode: BuildMode) {
        val project = SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"root\"\ninclude(\"sample\")\n")
            .file(
                "build.gradle.kts",
                """
                val stagingDeps = configurations.dependencyScope("stagingDeps")
                val staging = configurations.resolvable("staging") {
                    extendsFrom(stagingDeps.get())
                    attributes.attribute(Attribute.of("dev.siroshun.gradle.plugins.publication", String::class.java), "maven-repository")
                }
                dependencies.add("stagingDeps", dependencies.project(mapOf("path" to ":sample")))
                tasks.register("collect") {
                    val files = staging.map { it.incoming.files }
                    inputs.files(staging) // makes the task depend on whatever builds the staging directory
                    doLast { files.get().forEach { println("staged=" + it.name) } }
                }
                """.trimIndent(),
            )
            .file(
                "sample/build.gradle.kts",
                """
                plugins {
                    `java-library`
                    id("dev.siroshun.gradle.plugins.maven-publication")
                }
                group = "com.example"
                version = "1.2.3"
                $complete
                """.trimIndent(),
            )
            .file("sample/src/main/java/Greeter.java", "/** Greets. */\npublic final class Greeter {\n    private Greeter() {}\n}\n")
        val outcome = Builds.run(project, version, mode, "-q", "collect")
        assertEquals(listOf("staged=staging"), outcome.lines())
        assertTrue(dir.resolve("sample/build/publication/staging/com/example/sample/1.2.3/sample-1.2.3.pom").exists(), outcome.output())
    }
}
