package dev.siroshun.gradle.plugins.testkit;

import org.gradle.testkit.runner.BuildResult;

import java.util.List;

/**
 * The result of a build, with helpers for asserting on what a user would see.
 */
public record BuildOutcome(BuildResult result) {

    public String output() {
        return result.getOutput();
    }

    /**
     * Non-blank lines of the output.
     */
    public List<String> lines() {
        return output().lines().filter(line -> !line.isBlank()).toList();
    }

    public void assertMaxLines(int max) {
        List<String> lines = lines();
        if (lines.size() > max) {
            throw new AssertionError("Output has " + lines.size() + " lines (max " + max + "):\n" + output());
        }
    }
}
