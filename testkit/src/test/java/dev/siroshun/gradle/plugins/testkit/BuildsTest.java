package dev.siroshun.gradle.plugins.testkit;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildsTest {

    @TempDir
    Path dir;

    static Stream<Object[]> matrix() {
        return GradleVersions.all().stream()
            .flatMap(v -> Stream.of(BuildMode.values()).map(m -> new Object[]{v, m}));
    }

    private SampleProject javaProject() {
        return new SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file("build.gradle.kts", "plugins { java }\n")
            .file("src/main/java/Hello.java", "class Hello {}\n");
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    void successfulQuietBuildPrintsNothing(String version, BuildMode mode) {
        Builds.run(javaProject(), version, mode, "-q", "build").assertMaxLines(0);
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    void compileErrorFailsTheBuild(String version, BuildMode mode) {
        javaProject().file("src/main/java/Broken.java", "class Broken { int x = \"s\"; }\n");
        BuildOutcome outcome = Builds.runAndFail(javaProject(), version, mode, "-q", "compileJava");
        assertTrue(outcome.output().contains("Broken.java"), outcome.output());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    void configurationCacheIsReused(String version) {
        SampleProject project = javaProject();
        Builds.run(project, version, BuildMode.CONFIGURATION_CACHE, "build");
        BuildOutcome second = Builds.run(project, version, BuildMode.CONFIGURATION_CACHE, "build");
        assertTrue(second.output().contains("Reusing configuration cache"), second.output());
    }

    static Stream<String> versions() {
        return GradleVersions.all().stream();
    }
}
