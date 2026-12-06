package dev.siroshun.gradle.plugins.testkit;

import java.util.List;

/**
 * Gradle features the plugins must work with. Each mode is a stricter superset of the previous one.
 */
public enum BuildMode {
    PLAIN(List.of("--no-configuration-cache")),
    CONFIGURATION_CACHE(List.of("--configuration-cache")),
    ISOLATED_PROJECTS(List.of("--configuration-cache", "-Dorg.gradle.unsafe.isolated-projects=true"));

    private final List<String> arguments;

    BuildMode(List<String> arguments) {
        this.arguments = arguments;
    }

    /**
     * The modes the tests run in. Isolated Projects includes the configuration cache, so the plain configuration-cache
     * mode is only for tests of cache reuse.
     */
    public static List<BuildMode> defaults() {
        return List.of(PLAIN, ISOLATED_PROJECTS);
    }

    List<String> arguments() {
        return arguments;
    }
}
