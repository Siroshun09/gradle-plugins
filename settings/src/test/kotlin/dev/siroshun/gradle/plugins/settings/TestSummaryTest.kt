package dev.siroshun.gradle.plugins.settings

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TestSummaryTest {

    @TempDir
    lateinit var dir: Path

    private fun report(name: String, content: String): Path = dir.resolve(name).also { Files.writeString(it, content) }

    @Test
    fun `location is the frame in the tests own source file, also for Kotlin and nested classes`() {
        val trace = "x\n at org.junit.Assert.fail(Assert.java:1)\n at a.FooTest\$Inner.t(FooTest.kt:42)\n at a.FooTestHelper.h(FooTestHelper.java:9)"
        assertEquals("FooTest.kt:42", TestSummary.location(trace, "a.FooTest\$Inner"))
    }

    @Test
    fun `an empty message falls back to the first line of the stack trace`() {
        val xml = report(
            "a.xml",
            """<testsuite tests="1" failures="1" errors="0" skipped="0" time="1"><testcase name="t" classname="a.T">
               <failure message="">java.lang.NullPointerException
               at a.T.t(T.java:3)</failure></testcase></testsuite>""",
        )
        assertEquals("java.lang.NullPointerException", TestSummary.fromXml(listOf(xml)).failures.single().message)
    }

    @Test
    fun `unparsable or foreign xml files are skipped`() {
        val good = report("good.xml", """<testsuite tests="2" failures="0" errors="0" skipped="0" time="1"/>""")
        val broken = report("broken.xml", "<testsuite tests=\"2\"")
        val foreign = report("foreign.xml", "<project/>")
        val summary = TestSummary.fromXml(listOf(broken, good, foreign))
        assertEquals(2, summary.passed)
    }
}
