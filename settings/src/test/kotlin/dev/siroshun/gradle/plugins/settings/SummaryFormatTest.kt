package dev.siroshun.gradle.plugins.settings

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

class SummaryFormatTest {

    private fun failure(n: Int) = TestFailure("a.FooTest.t$n", "FooTest.java:$n", "expected: <1> but was: <2>")

    @Test
    fun `success is a single line`() {
        val lines = SummaryFormat.lines(TestSummary(608, 0, 0, 11.2, emptyList()), null)
        assertEquals(listOf("OK test: 608 passed, 0 failed, 0 skipped (11.20s)"), lines)
    }

    @Test
    fun `no tests and no failure prints nothing`() {
        assertEquals(emptyList<String>(), SummaryFormat.lines(TestSummary.EMPTY, null))
    }

    @Test
    fun `build failure without tests is one line`() {
        assertEquals(listOf("FAIL build: boom"), SummaryFormat.lines(TestSummary.EMPTY, "boom"))
    }

    @Test
    fun `a failing test shows its location and the expected and actual values`() {
        val lines = SummaryFormat.lines(TestSummary(4, 1, 0, 0.09, listOf(failure(7))), "Execution failed")
        assertEquals(
            listOf(
                "FAIL test: 4 passed, 1 failed, 0 skipped (0.09s)",
                "  a.FooTest.t7  (FooTest.java:7)",
                "    expected: <1> but was: <2>",
            ),
            lines,
        )
    }

    @Test
    fun `failures over the limit are counted, not listed`() {
        val failures = (1..13).map(::failure)
        val lines = SummaryFormat.lines(TestSummary(0, 13, 0, 1.0, failures), "Execution failed")
        assertEquals(1 + 10 * 2 + 1, lines.size)
        assertEquals("  ... and 3 more failures (see build/reports/tests)", lines.last())
    }

    @Test
    fun `a build failure after passing tests says what failed`() {
        val lines = SummaryFormat.lines(TestSummary(5, 0, 0, 1.0, emptyList()), "Execution failed for task ':publish'.")
        assertEquals(
            listOf("FAIL test: 5 passed, 0 failed, 0 skipped (1.00s)", "FAIL build: Execution failed for task ':publish'."),
            lines,
        )
    }

    @Test
    fun `json escapes special characters`() {
        val json = SummaryFormat.json(
            TestSummary(0, 1, 0, 1.0, listOf(TestFailure("a.T.t", "", "say \"hi\"\nnext\\"))),
            "x",
        )
        assertTrue(json.contains("\"message\":\"say \\\"hi\\\"\\nnext\\\\\""), json)
        assertTrue(json.startsWith("{\"status\":\"FAIL\""), json)
    }
}
