package dev.siroshun.gradle.plugins.testkit;

import org.gradle.testkit.runner.GradleRunner;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs builds of {@link SampleProject}s.
 */
public final class Builds {

    private Builds() {
    }

    /**
     * Runs the build and expects it to succeed.
     */
    public static BuildOutcome run(SampleProject project, String gradleVersion, BuildMode mode, String... arguments) {
        return new BuildOutcome(runner(project, gradleVersion, mode, arguments).build());
    }

    /**
     * Runs the build and expects it to fail.
     */
    public static BuildOutcome runAndFail(SampleProject project, String gradleVersion, BuildMode mode, String... arguments) {
        return new BuildOutcome(runner(project, gradleVersion, mode, arguments).buildAndFail());
    }

    private static GradleRunner runner(SampleProject project, String gradleVersion, BuildMode mode, String... arguments) {
        List<String> args = new ArrayList<>(mode.arguments());
        args.addAll(List.of(arguments));
        GradleRunner runner = GradleRunner.create()
            .withProjectDir(project.dir().toFile())
            .withGradleVersion(gradleVersion)
            .withArguments(args);
        // The plugin under test is on the classpath only when this runs from a plugin module's tests.
        if (Builds.class.getClassLoader().getResource("plugin-under-test-metadata.properties") != null) {
            runner.withPluginClasspath();
        }
        return runner;
    }
}
