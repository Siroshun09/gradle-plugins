package dev.siroshun.gradle.plugins.jcommon

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** The jdk { } block as a user of the plugin sees it. */
class JdkTest {

    @TempDir
    lateinit var dir: Path


    private fun project(jdkBlock: String, extraBuildScript: String = ""): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
        .file(
            "build.gradle.kts",
            """
            plugins { id("dev.siroshun.gradle.plugins.jcommon") }
            $jdkBlock
            tasks.register("show") {
                val release = tasks.compileJava.flatMap { it.options.release }
                val buildJdk = java.toolchain.languageVersion
                val extra = tasks.names.filter { it.startsWith("testOn") }.sorted()
                val published = configurations.apiElements.map {
                    it.attributes.getAttribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE)
                }
                doLast { println("release=${'$'}{release.get()} buildJdk=${'$'}{buildJdk.get()} extra=${'$'}extra published=${'$'}{published.get()}") }
            }
            """.trimIndent() + "\n" + extraBuildScript,
        )

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `release is applied to javac and the build JDK is the highest testOn`(version: String, mode: BuildMode) {
        val outcome = Builds.run(project("jdk { release = 21; testOn(21, 25) }"), version, mode, "-q", "show")
        assertEquals(listOf("release=21 buildJdk=25 extra=[testOn21, testOn25] published=21"), outcome.lines())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `check runs the extra JDKs and quick does not`(version: String) {
        val project = project("jdk { release = 21; testOn(21, 25) }")
        val check = Builds.run(project, version, BuildMode.PLAIN, "check", "--dry-run").output()
        val quick = Builds.run(project, version, BuildMode.PLAIN, "quick", "--dry-run").output()
        assertTrue(":testOn21 SKIPPED" in check && ":test SKIPPED" in check && ":testOn25" !in check, check)
        assertTrue(":test SKIPPED" in quick && ":testOn21" !in quick, quick)
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `without testOn there are no extra test tasks`(version: String, mode: BuildMode) {
        val outcome = Builds.run(project("jdk { release = 21 }"), version, mode, "-q", "show")
        assertEquals(listOf("release=21 buildJdk=21 extra=[] published=21"), outcome.lines())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `describe prints the JDKs`(version: String) {
        val outcome = Builds.run(project("jdk { release = 21; testOn(21, 25) }"), version, BuildMode.PLAIN, "-q", "describe")
        val text = outcome.output()
        assertTrue("# sample (jcommon)" in text && "- release: 21" in text, text)
        assertTrue("- build JDK: 25" in text && "- testOn: 21, 25" in text, text)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a missing release fails with the fix`(version: String) {
        val outcome = Builds.runAndFail(project(""), version, BuildMode.PLAIN, "-q", "show")
        assertTrue(outcome.output().contains("release is not set."), outcome.output())
        assertTrue(outcome.output().contains("Possible solution: set the lowest Java version you support, e.g. jdk { release = 21 }."), outcome.output())
        outcome.assertMaxLines(20)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `testOn below release fails with the fix`(version: String) {
        val outcome = Builds.runAndFail(project("jdk { release = 21; testOn(17, 25) }"), version, BuildMode.PLAIN, "-q", "show")
        assertTrue(outcome.output().contains("testOn(17) is below release(21)."), outcome.output())
        assertTrue(outcome.output().contains("Possible solution: use testOn(25) or lower release."), outcome.output())
    }

    // Needs network access (downloads JUnit). Runs on the JVM of this test, which is the build JDK of the sample.
    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `quick runs the tests with JUnit Platform on the build JDK`(version: String) {
        val junit = requireNotNull(System.getProperty("testkit.junitVersion"))
        val project = project(
            "jdk { release = ${Runtime.version().feature()} }",
            """
            repositories { mavenCentral() }
            dependencies {
                testImplementation(platform("org.junit:junit-bom:$junit"))
                testImplementation("org.junit.jupiter:junit-jupiter")
                testRuntimeOnly("org.junit.platform:junit-platform-launcher")
            }
            """.trimIndent(),
        )
            .file("src/test/java/SampleTest.java", "class SampleTest { @org.junit.jupiter.api.Test void t() {} }\n")
        Builds.run(project, version, BuildMode.ISOLATED_PROJECTS, "-q", "quick")
        val report = dir.resolve("build/test-results/test/TEST-SampleTest.xml").toFile().readText()
        assertTrue(report.contains("tests=\"1\""), report)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a project without a release can still be asked what it is`(version: String) {
        Builds.run(project(""), version, BuildMode.PLAIN, "-q", "help")
    }
}
