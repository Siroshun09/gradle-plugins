package dev.siroshun.gradle.plugins.testkit;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.provider.Arguments;

/**
 * The Gradle versions the sample projects are run on, given by the {@code testkit.gradleVersions} system property.
 */
public final class GradleVersions {

    private GradleVersions() {
    }

    public static List<String> all() {
        String property = System.getProperty("testkit.gradleVersions");
        if (property == null) {
            throw new IllegalStateException("testkit.gradleVersions is not set: run these tests through Gradle");
        }
        return Arrays.stream(property.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }

    /** For {@code @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")}. */
    public static List<String> versions() {
        return all();
    }

    /** For {@code @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")}: every version in every default mode. */
    public static List<Arguments> matrix() {
        return all().stream()
            .flatMap(version -> BuildMode.defaults().stream().map(mode -> Arguments.of(version, mode)))
            .toList();
    }
}
