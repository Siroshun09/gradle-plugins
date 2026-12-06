package dev.siroshun.gradle.plugins.jcommon

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/**
 * `fix` and `check` as a user sees them. Needs network access (the import cleanup downloads google-java-format).
 */
class FixTest {

    @TempDir
    lateinit var dir: Path

    companion object {
        @JvmStatic
        fun versions(): List<String> = GradleVersions.all()

        @JvmStatic
        fun matrix(): List<Arguments> =
            GradleVersions.all().flatMap { v -> BuildMode.entries.map { m -> Arguments.of(v, m) } }
    }

    private val messy = """
        import java.util.List;
        import static java.util.Objects.requireNonNull;
        import com.example.Foo;
        import java.util.Map;
        import javax.annotation.Nullable;
        import java.io.File;

        class A {${" "}${" "}
            List<String> list;
            Map<String, Foo> map;
            @Nullable Object o = requireNonNull(null);
        }""".trimIndent()

    private val fixed = """
        import com.example.Foo;

        import javax.annotation.Nullable;
        import java.util.List;
        import java.util.Map;

        import static java.util.Objects.requireNonNull;

        class A {
            List<String> list;
            Map<String, Foo> map;
            @Nullable Object o = requireNonNull(null);
        }
        """.trimIndent()

    private fun project(): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
        .file("build.gradle.kts", "plugins { id(\"dev.siroshun.gradle.plugins.jcommon\") }\njdk { release = 21 }\nrepositories { mavenCentral() }\n")
        .file("src/main/java/A.java", messy)
        .file("src/test/resources/Sample.java", messy)
        .file("scripts/B.java", messy)

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `fix cleans the imports and whitespace, then check passes`(version: String, mode: BuildMode) {
        val project = project()

        val before = Builds.runAndFail(project, version, mode, "-q", "spotlessCheck")
        assertTrue(before.output().contains("A.java"), before.output())

        Builds.run(project, version, mode, "-q", "fix")
        assertEquals(fixed + "\n", dir.resolve("src/main/java/A.java").readText())

        Builds.run(project, version, mode, "-q", "spotlessCheck").assertMaxLines(0)

        // Only source directories are touched: not resources, not files elsewhere.
        assertEquals(messy, dir.resolve("src/test/resources/Sample.java").readText())
        assertEquals(messy, dir.resolve("scripts/B.java").readText())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `fix converts CRLF to LF`(version: String) {
        val project = project().file("src/main/java/A.java", fixed.replace("\n", "\r\n") + "\r\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "fix")
        assertEquals(fixed + "\n", dir.resolve("src/main/java/A.java").readText())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `check fails on drift`(version: String) {
        val outcome = Builds.runAndFail(project(), version, BuildMode.PLAIN, "-q", "check", "-x", "compileJava")
        assertTrue(outcome.output().contains("spotlessJava"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `check enforces the fixes and quick does not`(version: String) {
        val check = Builds.run(project(), version, BuildMode.PLAIN, "check", "--dry-run").output()
        val quick = Builds.run(project(), version, BuildMode.PLAIN, "quick", "--dry-run").output()
        assertTrue(":spotlessCheck SKIPPED" in check, check)
        assertTrue("spotless" !in quick, quick)
    }
}
