package dev.siroshun.gradle.plugins.testkit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A GnuPG key made for one test, in a temporary GnuPG home (the keys of the machine are never touched).
 *
 * <p>Without {@code gpg} the test is skipped, except on GitHub Actions, where it fails: signing must be verified there.
 */
public final class ThrowawayGpgKey implements AutoCloseable {

    public static final String ID = "test@example.invalid";

    private final Path home;

    private ThrowawayGpgKey(Path home) {
        this.home = home;
    }

    public static ThrowawayGpgKey create() throws IOException {
        Path home = Files.createTempDirectory("gnupg");
        ThrowawayGpgKey key = new ThrowawayGpgKey(home);
        int exit;
        try {
            exit = key.gpg("--pinentry-mode", "loopback", "--passphrase", "", "--quick-gen-key", ID, "default", "default", "never");
        } catch (IOException e) {
            key.close();
            if ("true".equals(System.getenv("GITHUB_ACTIONS"))) {
                Assertions.fail("gpg is not installed, but the signing of artifacts must be verified on GitHub Actions");
            }
            Assumptions.abort("gpg is not installed here");
            throw e;
        }
        if (exit != 0) {
            key.close();
            Assertions.fail("gpg could not generate a throwaway key");
        }
        return key;
    }

    /** The Gradle arguments that make the signing plugin use this key. */
    public List<String> gradleArguments() {
        return List.of("-Psigning.gnupg.keyName=" + ID, "-Psigning.gnupg.homeDir=" + home, "-Psigning.gnupg.passphrase=");
    }

    /** Whether {@code signature} is a valid signature of {@code file}. */
    public boolean verifies(Path signature, Path file) throws IOException {
        return gpg("--verify", signature.toString(), file.toString()) == 0;
    }

    private int gpg(String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of("gpg", "--homedir", home.toString(), "--batch"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            return process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    @Override
    public void close() throws IOException {
        try {
            new ProcessBuilder("gpgconf", "--homedir", home.toString(), "--kill", "gpg-agent")
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
        } catch (IOException | InterruptedException ignored) {
            // no gpgconf: nothing was started
        }
        try (var paths = Files.walk(home)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
