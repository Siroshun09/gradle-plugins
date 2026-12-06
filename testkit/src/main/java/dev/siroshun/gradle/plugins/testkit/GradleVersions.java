package dev.siroshun.gradle.plugins.testkit;

import java.util.Arrays;
import java.util.List;

/**
 * The Gradle versions the sample projects are run on, given by the {@code testkit.gradleVersions} system property.
 */
public final class GradleVersions {

    private GradleVersions() {
    }

    public static List<String> all() {
        return Arrays.stream(System.getProperty("testkit.gradleVersions", "9.9.3").split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }
}
