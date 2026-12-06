package dev.siroshun.gradle.plugins.jcommon

import org.gradle.api.GradleException

/**
 * Which JDK does what (design 5.3):
 *
 * - [release]: `--release` of javac, the lowest Java version the artifact supports
 * - [buildJdk]: the JDK that compiles and runs the default `test` task: `max(release, testOn)`
 * - [testOn]: every JDK the tests must pass on; [extraTestJdks] are those other than [buildJdk]
 */
internal class JdkPlan private constructor(val release: Int, val testOn: List<Int>) {

    val buildJdk: Int = testOn.max()

    val extraTestJdks: List<Int> = testOn.filter { it != buildJdk }

    companion object {
        /**
         * @param testOn empty means "only on [release]"
         * @throws InvalidConfigurationException when the combination makes no sense, with the fix in the message
         */
        fun of(release: Int?, testOn: List<Int>): JdkPlan {
            if (release == null) {
                throw InvalidConfigurationException(
                    "release is not set.",
                    "set the lowest Java version you support, e.g. jdk { release = 21 }."
                )
            }
            val tests = testOn.ifEmpty { listOf(release) }.distinct().sorted()
            val below = tests.filter { it < release }
            if (below.isNotEmpty()) {
                throw InvalidConfigurationException(
                    "testOn(${below.joinToString()}) is below release($release).",
                    "use testOn(${tests.filter { it >= release }.ifEmpty { listOf(release) }.joinToString()}) or lower release."
                )
            }
            return JdkPlan(release, tests)
        }
    }
}

/** A configuration mistake. The message says what is wrong and how to fix it. */
internal class InvalidConfigurationException(problem: String, solution: String) :
    GradleException("Invalid JDK configuration\n  $problem\n  Possible solution: $solution")
