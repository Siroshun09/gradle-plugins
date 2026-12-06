package dev.siroshun.gradle.plugins.settings

import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** One failed test case. */
data class TestFailure(val test: String, val location: String, val message: String)

/** The aggregated result of the test suites that ran in one build. */
data class TestSummary(
    val passed: Int,
    val failed: Int,
    val skipped: Int,
    val seconds: Double,
    val failures: List<TestFailure>,
) {
    val total: Int get() = passed + failed + skipped

    companion object {
        val EMPTY = TestSummary(0, 0, 0, 0.0, emptyList())

        /** Reads JUnit XML reports (the format Gradle's `Test` task writes). */
        fun fromXml(files: List<Path>): TestSummary {
            var tests = 0
            var failed = 0
            var skipped = 0
            var seconds = 0.0
            val failures = mutableListOf<TestFailure>()
            for (file in files) {
                val factory = DocumentBuilderFactory.newInstance()
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                val suite = factory.newDocumentBuilder().parse(file.toFile()).documentElement
                tests += suite.getAttribute("tests").toInt()
                failed += suite.getAttribute("failures").toInt() + suite.getAttribute("errors").toInt()
                skipped += suite.getAttribute("skipped").toIntOrNull() ?: 0
                seconds += suite.getAttribute("time").toDoubleOrNull() ?: 0.0
                val cases = suite.getElementsByTagName("testcase")
                for (i in 0 until cases.length) {
                    val case = cases.item(i) as Element
                    val problem = firstChild(case, "failure") ?: firstChild(case, "error") ?: continue
                    val className = case.getAttribute("classname")
                    failures += TestFailure(
                        test = "$className.${case.getAttribute("name")}",
                        location = location(problem.textContent, className.substringAfterLast('.')),
                        message = problem.getAttribute("message"),
                    )
                }
            }
            return TestSummary(tests - failed - skipped, failed, skipped, seconds, failures)
        }

        private fun firstChild(parent: Element, tag: String): Element? {
            val nodes = parent.getElementsByTagName(tag)
            return if (nodes.length == 0) null else nodes.item(0) as Element
        }

        // The first stack frame in the test class itself, e.g. "FooTest.java:12".
        private fun location(stackTrace: String, simpleClassName: String): String =
            Regex("""\(([A-Za-z0-9_$]+\.java:\d+)\)""").findAll(stackTrace)
                .map { it.groupValues[1] }
                .firstOrNull { it.startsWith(simpleClassName) } ?: ""
    }
}
