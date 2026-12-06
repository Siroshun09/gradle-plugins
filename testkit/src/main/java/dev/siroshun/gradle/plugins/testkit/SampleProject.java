package dev.siroshun.gradle.plugins.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A Gradle project written to a directory, used as the input of a build under test.
 */
public final class SampleProject {

    private final Path dir;

    public SampleProject(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    /**
     * Writes a file in the project. Parent directories are created.
     */
    public SampleProject file(String relativePath, String content) {
        try {
            Path target = dir.resolve(relativePath);
            Files.createDirectories(target.getParent());
            Files.writeString(target, content);
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
