package dev.siroshun.gradle.plugins.jcommon

import org.gradle.api.GradleException

/**
 * Which JDK does what (design 5.3):
 *
 * - [release]: `--release` of javac, the lowest Java version the artifact supports
 * - [buildJdk]: the JDK that compiles and runs the default `test` task: `max(release, testOn)`
 * - [testOn]: every JDK the tests must pass on; [extraTestJdks] are those other than [buildJdk]
 */
class JdkPlan private constructor(val release: Int, val testOn: List<Int>) {

    val buildJdk: Int = testOn.max()

    val extraTestJdks: List<Int> = testOn.filter { it != buildJdk }

    companion object {
        private const val MIN_VERSION = 8
        private const val FIRST_RELEASE_FLAG_JDK = 9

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
            val invalid = (listOf(release) + testOn).filter { it < MIN_VERSION }
            if (invalid.isNotEmpty()) {
                throw InvalidConfigurationException(
                    "${invalid.joinToString()} is not a Java version.",
                    "use the feature release number, e.g. 21 for Java 21 (the lowest supported here is $MIN_VERSION)."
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
            if (tests.max() < FIRST_RELEASE_FLAG_JDK) {
                throw InvalidConfigurationException(
                    "JDK ${tests.max()} would build this project, but javac supports --release only from JDK $FIRST_RELEASE_FLAG_JDK.",
                    "add a newer JDK to testOn, e.g. testOn(${tests.joinToString()}, 21)."
                )
            }
            return JdkPlan(release, tests)
        }
    }
}

/** A configuration mistake. The message says what is wrong and how to fix it. */
class InvalidConfigurationException(problem: String, solution: String) :
    GradleException("Invalid JDK configuration\n  $problem\n  Possible solution: $solution")
