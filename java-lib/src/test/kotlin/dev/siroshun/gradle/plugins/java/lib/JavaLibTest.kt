package dev.siroshun.gradle.plugins.java.lib

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** A library project as a user writes it. Needs network access (JUnit is downloaded). */
class JavaLibTest {

    @TempDir
    lateinit var dir: Path

    companion object {
        @JvmStatic
        fun versions(): List<String> = GradleVersions.all()

        @JvmStatic
        fun matrix(): List<Arguments> =
            GradleVersions.all().flatMap { v -> BuildMode.entries.map { m -> Arguments.of(v, m) } }
    }

    private fun library(): SampleProject {
        val junit = junitVersion()
        return SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "gradle/libs.versions.toml",
                """
                [versions]
                junit = "$junit"

                [libraries]
                junit-bom = { module = "org.junit:junit-bom", version.ref = "junit" }
                """.trimIndent() + "\n",
            )
            .file(
                "build.gradle.kts",
                """
                plugins { id("dev.siroshun.gradle.plugins.java-lib") }
                jdk { release = ${Runtime.version().feature()} }
                repositories { mavenCentral() }
                tests { junit(libs.junit.bom) }
                publication {
                    description = "A sample library"
                    github("siroshun09/sample")
                    apache2()
                    developer("siroshun09")
                }
                dependencies { compileOnlyApi("org.jetbrains:annotations:26.1.0") }
                """.trimIndent(),
            )
            .file("src/main/java/Greeter.java", "public class Greeter { public String greet() { return \"hello\"; } }\n")
            .file(
                "src/test/java/GreeterTest.java",
                """
                import org.junit.jupiter.api.Test;

                import static org.junit.jupiter.api.Assertions.assertEquals;

                class GreeterTest {
                    @Test void greets() { assertEquals("hello", new Greeter().greet()); }
                }
                """.trimIndent() + "\n",
            )
    }

    private fun junitVersion(): String = requireNotNull(System.getProperty("testkit.junitVersion")) { "run these tests through Gradle" }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `a library builds, tests and checks with one command`(version: String, mode: BuildMode) {
        val outcome = Builds.run(library(), version, mode, "-q", "check")
        assertTrue(dir.resolve("build/test-results/test/TEST-GreeterTest.xml").toFile().exists(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `compileOnlyApi is exposed to consumers`(version: String) {
        val project = library().file(
            "build.gradle.kts",
            dir.resolve("build.gradle.kts").toFile().readText() + """

            tasks.register("exposed") {
                val api = configurations.apiElements.map { c -> c.allDependencies.map { it.name } }
                val runtime = configurations.runtimeElements.map { c -> c.allDependencies.map { it.name } }
                doLast { println("api=" + api.get() + " runtime=" + runtime.get()) }
            }
            """.trimIndent(),
        )
        val outcome = Builds.run(project, version, BuildMode.PLAIN, "-q", "exposed")
        // On the compile classpath of consumers, but not on their runtime classpath.
        assertTrue(outcome.output().contains("api=[annotations] runtime=[]"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `junit accepts a notation too`(version: String) {
        val junit = junitVersion()
        val project = library().file(
            "build.gradle.kts",
            """
            plugins { id("dev.siroshun.gradle.plugins.java-lib") }
            jdk { release = ${Runtime.version().feature()} }
            repositories { mavenCentral() }
            tests { junit("org.junit:junit-bom:$junit") }
            """.trimIndent(),
        )
        val outcome = Builds.run(project, version, BuildMode.PLAIN, "-q", "dependencies", "--configuration", "testRuntimeClasspath")
        assertTrue(outcome.output().contains("org.junit.platform:junit-platform-launcher"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `check fails when the publication is not described`(version: String) {
        val project = library().file(
            "build.gradle.kts",
            """
            plugins { id("dev.siroshun.gradle.plugins.java-lib") }
            jdk { release = ${Runtime.version().feature()} }
            repositories { mavenCentral() }
            tests { junit(libs.junit.bom) }
            """.trimIndent(),
        )
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "check")
        assertTrue(outcome.output().contains("description"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `only the root project gets the upload tasks`(version: String) {
        val project = library()
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\ninclude(\"sub\")\n")
            .file(
                "sub/build.gradle.kts",
                """
                plugins { id("dev.siroshun.gradle.plugins.java-lib") }
                jdk { release = ${Runtime.version().feature()} }
                """.trimIndent(),
            )
        val outcome = Builds.run(project, version, BuildMode.PLAIN, "-q", "tasks", "--all")
        val upload = outcome.output().lines().count { it.contains("uploadToMavenCentralPortal") }
        assertTrue(upload == 1, outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the root project is the module of a single-module repository`(version: String) {
        val outcome = Builds.run(library(), version, BuildMode.PLAIN, "-q", "dependencies", "--configuration", "centralModules")
        assertTrue(outcome.output().contains("project sample"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `describe tells the type and where it publishes`(version: String) {
        val text = Builds.run(library(), version, BuildMode.PLAIN, "-q", "describe").output()
        assertTrue("(java-lib)" in text && "https://github.com/siroshun09/sample" in text, text)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `describe says when the publication is not configured`(version: String) {
        val project = library().file(
            "build.gradle.kts",
            "plugins { id(\"dev.siroshun.gradle.plugins.java-lib\") }\njdk { release = ${Runtime.version().feature()} }\n",
        )
        val text = Builds.run(project, version, BuildMode.PLAIN, "-q", "describe").output()
        assertTrue("not configured (publication { })" in text, text)
    }
}
