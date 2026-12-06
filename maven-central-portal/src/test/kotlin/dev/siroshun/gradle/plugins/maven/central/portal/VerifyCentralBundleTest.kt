package dev.siroshun.gradle.plugins.maven.central.portal

import java.nio.file.Files
import java.nio.file.Path
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** What the verification accepts and refuses in a staging directory, without running a build. */
class VerifyCentralBundleTest {

    @TempDir
    lateinit var staging: Path

    private fun stage(vararg names: String) {
        val dir = Files.createDirectories(staging.resolve("com/example/lib/1.0.0"))
        names.forEach { Files.writeString(dir.resolve(it), "x") }
    }

    private val complete = listOf("pom", "jar", "-sources.jar", "-javadoc.jar").map { if (it.startsWith("-")) "lib-1.0.0$it" else "lib-1.0.0.$it" }

    private fun verify() = ProjectBuilder.builder().build().tasks.register("verify", VerifyCentralBundle::class.java).get().apply {
        stagingDirectories.from(staging)
        declaredModules.set(1)
    }.verify()

    @Test
    fun `a complete signed module passes`() {
        stage(*(complete + complete.map { "$it.asc" } + complete.map { "$it.sha1" }).toTypedArray())
        assertDoesNotThrow { verify() }
    }

    @Test
    fun `a file other than the jars and the POM must be signed too`() {
        stage(*(complete + complete.map { "$it.asc" } + "lib-1.0.0.module").toTypedArray())
        val e = assertThrows(GradleException::class.java) { verify() }
        assertTrue(e.message!!.contains("lib-1.0.0.module is not signed."), e.message)
    }

    @Test
    fun `a missing javadoc jar is reported with what Central requires`() {
        val without = complete - "lib-1.0.0-javadoc.jar"
        stage(*(without + without.map { "$it.asc" }).toTypedArray())
        val e = assertThrows(GradleException::class.java) { verify() }
        assertTrue(e.message!!.contains("lib-1.0.0-javadoc.jar is missing."), e.message)
    }
}
