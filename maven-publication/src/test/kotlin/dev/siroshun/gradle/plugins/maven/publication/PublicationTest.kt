package dev.siroshun.gradle.plugins.maven.publication

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import dev.siroshun.gradle.plugins.testkit.ThrowawayGpgKey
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
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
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
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `the staging directory holds only the publication being made`(version: String) {
        val old = staged("1.2.2").also { Files.createDirectories(it) }
        Files.writeString(old.resolve("leftover.txt"), "x")

        Builds.run(project(complete), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")

        assertFalse(old.exists(), "an older version was left in the staging directory")
        assertTrue(staged().exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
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
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `publishing to staging needs a complete POM and stages nothing otherwise`(version: String) {
        val outcome = Builds.runAndFail(project(""), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")
        assertTrue(outcome.output().contains("Invalid publication"), outcome.output())
        assertFalse(dir.resolve("build/publication/staging").exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a blank description and a repository that is not owner-name are rejected`(version: String) {
        val publication = "publication { description = \" \"; github(\"Siroshun09\"); apache2(); developer(\"x\") }"
        val output = Builds.runAndFail(project(publication), version, BuildMode.PLAIN, "-q", "verifyPublication").output()
        assertTrue(output.contains("description is not set."), output)
        assertTrue(output.contains("the repository \"Siroshun09\" is not owner/name."), output)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a project without the java plugin is left alone`(version: String) {
        val project = SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"root\"\n")
            .file("build.gradle.kts", "plugins { base; id(\"dev.siroshun.gradle.plugins.maven-publication\") }\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "check").assertMaxLines(0)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a developer can have a name different from the id`(version: String) {
        val publication = complete.replace("developer(\"someone\")", "developer(\"someone\", \"Some One\")")
        Builds.run(project(publication), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")
        val pom = staged().resolve("sample-1.2.3.pom").readText()
        assertTrue(pom.contains("<id>someone</id>") && pom.contains("<name>Some One</name>"), pom)
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `a configured key signs every artifact with a signature that verifies`(version: String, mode: BuildMode) {
        ThrowawayGpgKey.create().use { key ->
            Builds.run(
                project(complete), version, mode, "-q", "publishAllPublicationsToStagingRepository",
                *key.gradleArguments().toTypedArray(),
            )

            listOf("sample-1.2.3.jar", "sample-1.2.3-sources.jar", "sample-1.2.3-javadoc.jar", "sample-1.2.3.pom").forEach { name ->
                val signature = staged().resolve("$name.asc")
                assertTrue(signature.exists(), "$name is not signed")
                assertTrue(key.verifies(signature, staged().resolve(name)), "$name.asc does not verify")
            }
        }
    }

    // The contract the Central bundle relies on: another project can ask for the staging directory and gets
    // it after the publish task has run.
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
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

    // Central needs the marker of a plugin id next to the plugin itself, or `plugins { id(...) }` cannot find it.
    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a Gradle plugin project stages its plugin marker with a complete POM`(version: String) {
        val project = SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "build.gradle.kts",
                """
                plugins {
                    `java-library`
                    `java-gradle-plugin`
                    id("dev.siroshun.gradle.plugins.maven-publication")
                }
                group = "com.example"
                version = "1.2.3"
                gradlePlugin {
                    plugins.create("greeter") {
                        id = "com.example.greeter"
                        implementationClass = "Greeter"
                    }
                }
                $complete
                """.trimIndent(),
            )
            .file("src/main/java/Greeter.java", "/** Greets. */\npublic class Greeter {}\n")

        Builds.run(project, version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")

        val marker = dir.resolve("build/publication/staging/com/example/greeter/com.example.greeter.gradle.plugin/1.2.3")
        val markerPom = marker.resolve("com.example.greeter.gradle.plugin-1.2.3.pom").readText()
        listOf("<description>Greets people.</description>", "<id>someone</id>", "<name>Apache License, Version 2.0</name>")
            .forEach { assertTrue(markerPom.contains(it), "$it is missing from the marker POM:\n$markerPom") }
        assertTrue(staged().resolve("sample-1.2.3.jar").exists())
        assertTrue(staged().resolve("sample-1.2.3.pom").exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a Gradle plugin project with an incomplete POM stages nothing and its marker is signed with a key`(version: String) {
        fun pluginProject(publication: String) = SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "build.gradle.kts",
                """
                plugins {
                    `java-library`
                    `java-gradle-plugin`
                    id("dev.siroshun.gradle.plugins.maven-publication")
                }
                group = "com.example"
                version = "1.2.3"
                gradlePlugin { plugins.create("greeter") { id = "com.example.greeter"; implementationClass = "Greeter" } }
                $publication
                """.trimIndent(),
            )
            .file("src/main/java/Greeter.java", "/** Greets. */\npublic class Greeter {}\n")

        val output = Builds.runAndFail(pluginProject(""), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository").output()
        assertTrue(output.contains("Invalid publication"), output)
        assertFalse(dir.resolve("build/publication/staging").exists())

        ThrowawayGpgKey.create().use { key ->
            Builds.run(
                pluginProject(complete), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository",
                *key.gradleArguments().toTypedArray(),
            )
            val markerDir = dir.resolve("build/publication/staging/com/example/greeter/com.example.greeter.gradle.plugin/1.2.3")
            val pom = markerDir.resolve("com.example.greeter.gradle.plugin-1.2.3.pom")
            assertTrue(key.verifies(markerDir.resolve("${pom.name}.asc"), pom), "the marker POM is not signed")
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a publication of the project's own is not staged`(version: String) {
        val extra = """
            publishing.publications.create<MavenPublication>("docs") { artifactId = "docs"; from(components["java"]) }
        """.trimIndent()
        Builds.run(project("$complete\n$extra"), version, BuildMode.PLAIN, "-q", "publishAllPublicationsToStagingRepository")
        assertTrue(staged().exists())
        assertFalse(dir.resolve("build/publication/staging/com/example/docs").exists())
    }
}
