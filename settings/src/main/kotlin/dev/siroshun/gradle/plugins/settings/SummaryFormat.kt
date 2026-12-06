package dev.siroshun.gradle.plugins.settings

/** Renders the end-of-build summary for people and agents. */
object SummaryFormat {

    const val MAX_FAILURES = 10

    /**
     * @param buildFailure the first line of the build failure, when the build failed
     */
    fun lines(summary: TestSummary, buildFailure: String?): List<String> {
        if (summary.total == 0) {
            return if (buildFailure == null) emptyList() else listOf("FAIL build: $buildFailure")
        }
        val lines = mutableListOf(
            "${status(summary, buildFailure)} test: ${summary.passed} passed, ${summary.failed} failed, ${summary.skipped} skipped " +
                "(${"%.2f".format(java.util.Locale.ROOT, summary.seconds)}s)"
        )
        for (failure in summary.failures.take(MAX_FAILURES)) {
            val location = if (failure.location.isEmpty()) "" else "  (${failure.location})"
            lines += "  ${failure.test}$location"
            failure.message.lines().forEach { lines += "    $it" }
        }
        val more = summary.failures.size - MAX_FAILURES
        if (more > 0) {
            lines += "  ... and $more more failures (see build/reports/tests)"
        }
        // Tests passed but something else failed: say what, otherwise the line above reads as a test failure.
        if (buildFailure != null && summary.failed == 0) {
            lines += "FAIL build: $buildFailure"
        }
        return lines
    }

    fun json(summary: TestSummary, buildFailure: String?): String = buildString {
        append("{\"status\":\"").append(status(summary, buildFailure)).append("\",")
        append("\"tests\":{\"passed\":${summary.passed},\"failed\":${summary.failed},\"skipped\":${summary.skipped},")
        append("\"seconds\":").append("%.3f".format(java.util.Locale.ROOT, summary.seconds)).append("},")
        append("\"buildFailure\":").append(buildFailure?.let { quote(it) } ?: "null").append(",")
        append("\"failures\":[")
        summary.failures.joinTo(this, ",") {
            "{\"test\":${quote(it.test)},\"location\":${quote(it.location)},\"message\":${quote(it.message)}}"
        }
        append("]}")
    }

    private fun status(summary: TestSummary, buildFailure: String?) =
        if (buildFailure != null || summary.failed > 0) "FAIL" else "OK"

    private fun quote(s: String): String = buildString {
        append('"')
        for (c in s) {
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c < ' ' -> append("\\u%04x".format(c.code))
                else -> append(c)
            }
        }
        append('"')
    }
}
