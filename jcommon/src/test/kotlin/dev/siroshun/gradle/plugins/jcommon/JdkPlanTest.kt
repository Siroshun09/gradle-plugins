package dev.siroshun.gradle.plugins.jcommon

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class JdkPlanTest {

    @Test
    fun `without testOn the tests run on the release`() {
        val plan = JdkPlan.of(21, emptyList())
        assertEquals(21, plan.buildJdk)
        assertEquals(emptyList<Int>(), plan.extraTestJdks)
    }

    @Test
    fun `the build JDK is the highest of release and testOn`() {
        val plan = JdkPlan.of(21, listOf(25, 21))
        assertEquals(25, plan.buildJdk)
        assertEquals(listOf(21), plan.extraTestJdks)
    }

    @Test
    fun `duplicates and order do not matter`() {
        assertEquals(listOf(21, 25), JdkPlan.of(21, listOf(25, 21, 25)).testOn)
    }

    @Test
    fun `a missing release says how to set it`() {
        val e = assertThrows(InvalidConfigurationException::class.java) { JdkPlan.of(null, emptyList()) }
        assertEquals(
            "Invalid JDK configuration\n  release is not set.\n  Possible solution: set the lowest Java version you support, e.g. jdk { release = 21 }.",
            e.message,
        )
    }

    @Test
    fun `testOn below release is rejected with the corrected call`() {
        val e = assertThrows(InvalidConfigurationException::class.java) { JdkPlan.of(21, listOf(17, 21, 25)) }
        assertEquals(
            "Invalid JDK configuration\n  testOn(17) is below release(21).\n  Possible solution: use testOn(21, 25) or lower release.",
            e.message,
        )
    }

    @Test
    fun `values that are not Java versions are rejected`() {
        val e = assertThrows(InvalidConfigurationException::class.java) { JdkPlan.of(0, listOf(-1)) }
        assertEquals(
            "Invalid JDK configuration\n  0, -1 is not a Java version.\n  Possible solution: use the feature release number, e.g. 21 for Java 21 (the lowest supported here is 8).",
            e.message,
        )
    }

    @Test
    fun `a build JDK without the release flag is rejected`() {
        val e = assertThrows(InvalidConfigurationException::class.java) { JdkPlan.of(8, emptyList()) }
        assertEquals(
            "Invalid JDK configuration\n  JDK 8 would build this project, but javac supports --release only from JDK 9.\n  Possible solution: add a newer JDK to testOn, e.g. testOn(8, 21).",
            e.message,
        )
    }
}
