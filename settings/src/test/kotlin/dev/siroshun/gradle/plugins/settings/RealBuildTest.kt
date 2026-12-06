package dev.siroshun.gradle.plugins.settings

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/**
 * The same summary, produced from a real JUnit run and a real compiler.
 *
 * Needs network access (the sample builds download JUnit). Only the isolated projects mode runs here: it is the
 * strictest one, and [SummaryTest] covers every mode and the configuration cache reuse.
 */
class RealBuildTest {

    @TempDir
    lateinit var dir: Path


    private val junitVersion = requireNotNull(System.getProperty("testkit.junitVersion")) {
        "testkit.junitVersion is set by the settings module's test task; run these tests through Gradle"
    }

    private fun project(testBody: String): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "plugins { id(\"dev.siroshun.gradle.plugins.settings\") }\nrootProject.name = \"sample\"\n")
        .file(
            "build.gradle.kts",
            """
            plugins { java }
            repositories { mavenCentral() }
            dependencies {
                testImplementation(platform("org.junit:junit-bom:$junitVersion"))
                testImplementation("org.junit.jupiter:junit-jupiter")
                testRuntimeOnly("org.junit.platform:junit-platform-launcher")
            }
            tasks.test { useJUnitPlatform() }
            """.trimIndent(),
        )
        .file("src/test/java/SampleTest.java", testBody)

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a failing assertion shows its location and the expected and actual values`(version: String) {
        val project = project(
            """
            import org.junit.jupiter.api.Test;
            import static org.junit.jupiter.api.Assertions.assertEquals;

            class SampleTest {
                @Test void passes() { }
                @Test void fails() { assertEquals("expected-value", "actual-value"); }
            }
            """.trimIndent(),
        )
        val outcome = Builds.runAndFail(project, version, BuildMode.ISOLATED_PROJECTS, "-q", "test")
        assertTrue(outcome.output().contains("FAIL test: 1 passed, 1 failed, 0 skipped"), outcome.output())
        assertTrue(outcome.output().contains("SampleTest.fails()  (SampleTest.java:6)"), outcome.output())
        assertTrue(outcome.output().contains("expected: <expected-value> but was: <actual-value>"), outcome.output())
        outcome.assertMaxLines(20)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a compile error stays within the output budget`(version: String) {
        val project = project("class SampleTest { int x = \"not an int\"; }\n")
        val outcome = Builds.runAndFail(project, version, BuildMode.ISOLATED_PROJECTS, "-q", "test")
        assertTrue(outcome.output().contains("incompatible types"), outcome.output())
        assertTrue(outcome.output().contains("FAIL build:"), outcome.output())
        assertTrue(outcome.lines().none { Regex("^(OK|FAIL) test:").containsMatchIn(it) }, outcome.output())
        outcome.assertMaxLines(30)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `passing tests give one line`(version: String) {
        val project = project(
            """
            import org.junit.jupiter.api.Test;

            class SampleTest { @Test void passes() { } }
            """.trimIndent(),
        )
        val outcome = Builds.run(project, version, BuildMode.ISOLATED_PROJECTS, "-q", "test")
        assertEquals(1, outcome.lines().size, outcome.output())
        assertTrue(outcome.lines().single().startsWith("OK test: 1 passed, 0 failed, 0 skipped"), outcome.output())
    }
}
