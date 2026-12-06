package dev.siroshun.gradle.plugins.settings

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant
import kotlin.io.path.readText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** The summary as a user sees it: what a build prints, and the summary.json it leaves. */
class SummaryTest {

    @TempDir
    lateinit var dir: Path

    // A task that writes a JUnit XML report, standing in for the Test task (no dependency download needed).
    private fun project(failures: Int = 0, passed: Int = 3): SampleProject {
        val cases = (1..passed).joinToString("") { """<testcase name="ok$it" classname="a.FooTest" time="0.01"/>""" } +
            (1..failures).joinToString("") {
                """<testcase name="bad$it" classname="a.FooTest" time="0.01">
                   <failure message="expected: &lt;1&gt; but was: &lt;2&gt;">org.opentest4j.AssertionFailedError: x
                   at a.FooTest.bad$it(FooTest.java:${it + 10})</failure></testcase>"""
            }
        return SampleProject(dir)
            .file("settings.gradle.kts", "plugins { id(\"dev.siroshun.gradle.plugins.settings\") }\nrootProject.name = \"sample\"\n")
            .file(
                "build.gradle.kts",
                """
                tasks.register("fakeTest") {
                    val out = layout.buildDirectory.file("test-results/test/TEST-a.FooTest.xml")
                    doLast {
                        out.get().asFile.parentFile.mkdirs()
                        out.get().asFile.writeText(${"\"\"\""}<testsuite name="a.FooTest" tests="${passed + failures}" skipped="0" failures="$failures" errors="0" time="0.5">$cases</testsuite>${"\"\"\""})
                        ${if (failures > 0) "throw GradleException(\"Test failed\")" else ""}
                    }
                }
                """.trimIndent(),
            )
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `a successful build prints one line`(version: String, mode: BuildMode) {
        val outcome = Builds.run(project(), version, mode, "-q", "fakeTest")
        assertEquals(listOf("OK test: 3 passed, 0 failed, 0 skipped (0.50s)"), outcome.lines())
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `a failed build shows the failing test with expected and actual`(version: String, mode: BuildMode) {
        val outcome = Builds.runAndFail(project(failures = 1), version, mode, "-q", "fakeTest")
        assertTrue(outcome.output().contains("FAIL test: 3 passed, 1 failed, 0 skipped (0.50s)"), outcome.output())
        assertTrue(outcome.output().contains("a.FooTest.bad1  (FooTest.java:11)"), outcome.output())
        assertTrue(outcome.output().contains("expected: <1> but was: <2>"), outcome.output())
        outcome.assertMaxLines(20)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `more than ten failures are counted instead of listed`(version: String) {
        val outcome = Builds.runAndFail(project(failures = 12), version, BuildMode.PLAIN, "-q", "fakeTest")
        assertTrue(outcome.output().contains("... and 2 more failures"), outcome.output())
        assertTrue(!outcome.output().contains("a.FooTest.bad11"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `reports from an earlier run are not counted`(version: String) {
        val stale = dir.resolve("build/test-results/test/TEST-a.OldTest.xml")
        Files.createDirectories(stale.parent)
        Files.writeString(stale, """<testsuite name="a.OldTest" tests="9" skipped="0" failures="9" errors="0" time="1"/>""")
        Files.setLastModifiedTime(stale, FileTime.from(Instant.now().minusSeconds(3600)))
        val outcome = Builds.run(project(), version, BuildMode.PLAIN, "-q", "fakeTest")
        assertEquals(listOf("OK test: 3 passed, 0 failed, 0 skipped (0.50s)"), outcome.lines())
    }

    // With the configuration cache reused, the plugin is not applied again: whatever it remembered at
    // configuration time must not decide which reports belong to this build.
    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a report from the previous build is not counted when the configuration cache is reused`(version: String) {
        val project = project().file(
            "build.gradle.kts",
            """
            tasks.register("fakeTest") {
                val out = layout.buildDirectory.file("test-results/test/TEST-a.FooTest.xml")
                val skip = layout.projectDirectory.file("skip")
                doLast {
                    if (skip.asFile.exists()) return@doLast
                    out.get().asFile.parentFile.mkdirs()
                    out.get().asFile.writeText(${"\"\"\""}<testsuite name="a.FooTest" tests="3" skipped="0" failures="0" errors="0" time="0.5"/>${"\"\"\""})
                }
            }
            """.trimIndent(),
        )
        val first = Builds.run(project, version, BuildMode.CONFIGURATION_CACHE, "-q", "fakeTest")
        assertEquals(listOf("OK test: 3 passed, 0 failed, 0 skipped (0.50s)"), first.lines())

        // Builds here follow each other within milliseconds; leave more than the plugin's mtime tolerance in between.
        Thread.sleep(500)
        Files.writeString(dir.resolve("skip"), "")
        val second = Builds.run(project, version, BuildMode.CONFIGURATION_CACHE, "fakeTest")
        assertTrue(second.output().contains("Reusing configuration cache"), second.output())
        assertTrue(!second.output().contains("OK test"), second.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `summary json is written`(version: String) {
        Builds.runAndFail(project(failures = 1), version, BuildMode.PLAIN, "-q", "fakeTest")
        val json = dir.resolve("build/reports/summary/summary.json").readText()
        assertTrue(json.startsWith("{\"status\":\"FAIL\""), json)
        assertTrue(json.contains("\"failed\":1"), json)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a build without tests prints nothing`(version: String) {
        val project = SampleProject(dir)
            .file("settings.gradle.kts", "plugins { id(\"dev.siroshun.gradle.plugins.settings\") }\n")
            .file("build.gradle.kts", "tasks.register(\"noop\")\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "noop").assertMaxLines(0)
    }
}
