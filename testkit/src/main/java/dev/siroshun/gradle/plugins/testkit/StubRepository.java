package dev.siroshun.gradle.plugins.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A local Maven repository of stub modules, so that tests do not download real ones. */
public final class StubRepository {

    private StubRepository() {
    }

    /** Adds a module whose jar has one file, in the layout of a Maven repository under {@code repo}. */
    public static void add(Path repo, String group, String name, String version, String entry) {
        Path base = repo.resolve(group.replace('.', '/')).resolve(name).resolve(version);
        try {
            Files.createDirectories(base);
            Files.writeString(
                    base.resolve(name + "-" + version + ".pom"),
                    "<project><modelVersion>4.0.0</modelVersion><groupId>" + group + "</groupId><artifactId>" + name
                            + "</artifactId><version>" + version + "</version></project>");
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(base.resolve(name + "-" + version + ".jar")))) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(1);
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
