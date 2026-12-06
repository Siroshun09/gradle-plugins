package dev.siroshun.gradle.plugins.paper.nms

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/**
 * A Paper plugin that uses the server's internals. paperweight resolves the dev bundle as soon as it is applied
 * (run-paper asks for it), so these tests use a real Paper version: the first run downloads the dev bundle.
 */
class PaperNmsTest {

    @TempDir
    lateinit var dir: Path


    private fun plugin(block: String, paper: String = "paperPlugin { paper(libs.paper) }"): SampleProject =
        SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "gradle/libs.versions.toml",
                "[libraries]\npaper = { module = \"io.papermc.paper:paper-api\", version = \"26.3.build.273-stable\" }\n",
            )
            .file(
                "build.gradle.kts",
                """
                plugins { id("dev.siroshun.gradle.plugins.paper-nms") }
                jdk { release = ${Runtime.version().feature()} }
                repositories { mavenCentral() }
                $paper
                $block
                tasks.register("show") {
                    val to = provider {
                        project.extensions.getByType<io.papermc.paperweight.userdev.PaperweightUserExtension>()
                            .addServerDependencyTo.get().map { it.name }.sorted()
                    }
                    doLast { println("server=" + to.get()) }
                }
                """.trimIndent(),
            )

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `the server is in the plugin by default and in the tests only when asked`(version: String) {
        val default = Builds.run(plugin(""), version, BuildMode.PLAIN, "-q", "show").lines().single { it.startsWith("server=") }
        assertEquals("server=[compileOnly, testImplementation]", default)
        val testsOnly = Builds.run(plugin("paperNms { inTestsOnly() }"), version, BuildMode.PLAIN, "-q", "show").lines().single { it.startsWith("server=") }
        assertEquals("server=[testImplementation]", testsOnly)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a missing Paper version is reported`(version: String) {
        val outcome = Builds.runAndFail(plugin("", paper = ""), version, BuildMode.PLAIN, "-q", "help")
        assertTrue("call paper(...) in paperPlugin { }" in outcome.output(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `the jar can keep Mojang's names`(version: String) {
        val project = plugin("paperNms { mojangProduction() }").file(
            "build.gradle.kts",
            dir.resolve("build.gradle.kts").toFile().readText() + "\n" + """
                tasks.register("reobf") {
                    val c = provider { project.extensions.getByType<io.papermc.paperweight.userdev.PaperweightUserExtension>().reobfArtifactConfiguration.get().toString() }
                    doLast { println("reobf=" + c.get()) }
                }
            """.trimIndent(),
        )
        val out = Builds.run(project, version, BuildMode.PLAIN, "-q", "reobf").output()
        assertTrue("MOJANG_PRODUCTION" in out || "mojang" in out.lowercase(), out)
    }
}
