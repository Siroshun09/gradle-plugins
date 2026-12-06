package dev.siroshun.gradle.plugins.jcommon

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/** Mockito is a test dependency and a Java agent of the test JVM. Needs network access (JUnit and Mockito are downloaded). */
class MockitoTest {

    @TempDir
    lateinit var dir: Path

    private fun project(): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
        .file(
            "gradle/libs.versions.toml",
            """
            [libraries]
            junit-bom = { module = "org.junit:junit-bom", version = "${requireNotNull(System.getProperty("testkit.junitVersion"))}" }
            mockito = { module = "org.mockito:mockito-core", version = "5.25.0" }
            """.trimIndent() + "\n",
        )
        .file(
            "build.gradle.kts",
            """
            plugins { id("dev.siroshun.gradle.plugins.jcommon") }
            jdk { release = ${Runtime.version().feature()} }
            repositories { mavenCentral() }
            tests {
                junit(libs.junit.bom)
                mockito(libs.mockito)
            }
            """.trimIndent(),
        )
        .file("src/main/java/Greeter.java", "public class Greeter { public String greet() { return \"hello\"; } }\n")
        .file(
            "src/test/java/GreeterTest.java",
            """
            import java.lang.management.ManagementFactory;
            import org.junit.jupiter.api.Test;
            import org.mockito.Mockito;

            import static org.junit.jupiter.api.Assertions.assertEquals;
            import static org.junit.jupiter.api.Assertions.assertTrue;

            class GreeterTest {
                @Test void mocks() {
                    Greeter greeter = Mockito.mock(Greeter.class);
                    Mockito.when(greeter.greet()).thenReturn("mocked");
                    assertEquals("mocked", greeter.greet());
                }

                @Test void mockitoIsAnAgent() {
                    assertTrue(ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                        .anyMatch(a -> a.startsWith("-javaagent:") && a.contains("mockito-core")));
                }
            }
            """.trimIndent() + "\n",
        )

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `mockito is a test dependency and the agent of the test JVM`(version: String, mode: BuildMode) {
        Builds.run(project(), version, mode, "-q", "test")
        assertTrue(dir.resolve("build/test-results/test/TEST-GreeterTest.xml").toFile().readText().contains("tests=\"2\""))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `the tasks of testOn get the agent too`(version: String) {
        val feature = Runtime.version().feature()
        val project = project().file(
            "build.gradle.kts",
            dir.resolve("build.gradle.kts").toFile().readText().replace("jdk { release = $feature }", "jdk { release = $feature; testOn($feature) }"),
        )
        Builds.run(project, version, BuildMode.PLAIN, "-q", "testOn$feature")
        assertTrue(dir.resolve("build/test-results/testOn$feature/TEST-GreeterTest.xml").toFile().readText().contains("tests=\"2\""))
    }
}
