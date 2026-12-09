package dev.siroshun.gradle.plugins.maven.repository

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/** The collected repository as a user sees it. */
class MavenRepositoryTest {

    @TempDir
    lateinit var dir: Path

    private val publication = """
        publication {
            description = "Does X."
            github("example/lib")
            apache2()
            developer("someone")
        }
    """.trimIndent()

    private fun source(name: String) = "/** Greets. */\npublic final class $name {\n    private $name() {}\n}\n"

    private fun project(version: String = "1.0.0", root: String = "mavenRepository { modules(\":a\", \":b\"); directory = layout.projectDirectory.dir(\"repository\") }"): SampleProject =
        SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"repo\"\ninclude(\"a\", \"b\")\n")
            .file("build.gradle.kts", "plugins { id(\"dev.siroshun.gradle.plugins.maven-repository\") }\n$root\n")
            .also { project ->
                listOf("a", "b").forEach {
                    project.file(
                        "$it/build.gradle.kts",
                        "plugins { `java-library`; id(\"dev.siroshun.gradle.plugins.maven-publication\") }\n" +
                            "group = \"com.example\"\nversion = \"$version\"\n$publication\n",
                    )
                    project.file("$it/src/main/java/${it.uppercase()}.java", source(it.uppercase()))
                }
            }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `the modules are collected, and earlier versions are kept`(version: String, mode: BuildMode) {
        Builds.run(project("1.0.0"), version, mode, "-q", "copyToMavenRepository")
        dir.resolve("repository/com/example/a/1.0.0/a-1.0.0.jar.asc").toFile().writeText("stale")
        Builds.run(project("1.1.0"), version, mode, "-q", "--no-watch-fs", "copyToMavenRepository")
        assertTrue(Files.exists(dir.resolve("repository/com/example/a/1.0.0/a-1.0.0.jar.asc")), "another version is untouched")
        val metadata = Files.readString(dir.resolve("repository/com/example/a/maven-metadata.xml"))
        assertTrue("<version>1.0.0</version>" in metadata && "<version>1.1.0</version>" in metadata, metadata)
        assertTrue("<latest>1.1.0</latest>" in metadata && "<release>1.1.0</release>" in metadata, metadata)
        listOf("a", "b").forEach { m ->
            listOf("1.0.0", "1.1.0").forEach { v ->
                listOf("jar", "pom").forEach { ext ->
                    assertTrue(Files.exists(dir.resolve("repository/com/example/$m/$v/$m-$v.$ext")), "$m-$v.$ext is missing")
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `without modules the build says what to do`(version: String) {
        val outcome = Builds.runAndFail(
            project(root = "mavenRepository { directory = layout.projectDirectory.dir(\"repository\") }"),
            version, BuildMode.PLAIN, "-q", "copyToMavenRepository",
        )
        assertTrue(outcome.output().contains("Possible solution: list the projects that apply maven-publication"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a version that is collected again is replaced as a whole`(version: String) {
        Builds.run(project(), version, BuildMode.PLAIN, "-q", "--no-watch-fs", "copyToMavenRepository")
        val stale = dir.resolve("repository/com/example/a/1.0.0/a-1.0.0.jar.asc")
        Files.writeString(stale, "stale")
        Builds.run(project(), version, BuildMode.PLAIN, "-q", "--no-watch-fs", "copyToMavenRepository")
        assertTrue(!Files.exists(stale), "a stale file stayed")
        assertTrue(Files.exists(dir.resolve("repository/com/example/a/1.0.0/a-1.0.0.jar")))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a module that does not publish and a missing directory are reported`(version: String) {
        val notPublishing = Builds.runAndFail(
            project(root = "mavenRepository { modules(\":a\", \":docs\"); directory = layout.projectDirectory.dir(\"repository\") }")
                .file("settings.gradle.kts", "rootProject.name = \"repo\"\ninclude(\"a\", \"b\", \"docs\")\n")
                .file("docs/build.gradle.kts", "plugins { base }\n"),
            version, BuildMode.PLAIN, "-q", "copyToMavenRepository",
        )
        assertTrue(notPublishing.output().contains("2 modules are listed, but only 1 publish."), notPublishing.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a missing directory is reported`(version: String) {
        val outcome = Builds.runAndFail(project(root = "mavenRepository { modules(\":a\") }"), version, BuildMode.PLAIN, "-q", "copyToMavenRepository")
        assertTrue(outcome.output().contains("mavenRepository.directory is not set"), outcome.output())
    }
}
