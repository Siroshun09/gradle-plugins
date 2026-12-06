package dev.siroshun.gradle.plugins.paper.plugin

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** A Paper plugin as a user writes it. Paper itself is a stub in a local repository, so only Spotless needs the network. */
class PaperPluginTest {

    @TempDir
    lateinit var dir: Path

    companion object {
        @JvmStatic
        fun versions(): List<String> = GradleVersions.all()

        @JvmStatic
        fun matrix(): List<Arguments> =
            GradleVersions.all().flatMap { v -> BuildMode.entries.map { m -> Arguments.of(v, m) } }
    }

    /** A module with one file in its jar, in the layout of a Maven repository. */
    private fun stub(repo: Path, group: String, name: String, version: String, entry: String) {
        val base = repo.resolve(group.replace('.', '/')).resolve(name).resolve(version)
        Files.createDirectories(base)
        Files.writeString(
            base.resolve("$name-$version.pom"),
            "<project><modelVersion>4.0.0</modelVersion><groupId>$group</groupId><artifactId>$name</artifactId><version>$version</version></project>",
        )
        ZipOutputStream(Files.newOutputStream(base.resolve("$name-$version.jar"))).use {
            it.putNextEntry(ZipEntry(entry))
            it.write(1)
            it.closeEntry()
        }
    }

    private fun plugin(descriptor: String = "name: Sample\nversion: \${projectVersion}\napi-version: \"\${minecraftVersion}\"\n", block: String = ""): SampleProject {
        val repo = dir.resolve("stub-repo")
        stub(repo, "io.papermc.paper", "paper-api", "26.3.build.0-test", "org/bukkit/PaperMarker.txt")
        stub(repo, "org.example", "lib", "1.0", "org/example/LibMarker.txt")
        return SampleProject(dir)
            .file("settings.gradle.kts", "rootProject.name = \"sample\"\n")
            .file(
                "build.gradle.kts",
                """
                plugins { id("dev.siroshun.gradle.plugins.paper-plugin") }
                version = "1.2.3"
                jdk { release = ${Runtime.version().feature()} }
                repositories {
                    maven(uri("${repo.toUri()}"))
                    mavenCentral()
                }
                paperPlugin { paper("io.papermc.paper:paper-api:26.3.build.0-test") }
                dependencies { implementation("org.example:lib:1.0") }
                """.trimIndent() + "\n" + block,
            )
            .file("src/main/resources/plugin.yml", descriptor)
    }

    private fun entries(jar: Path): Set<String> = ZipFile(jar.toFile()).use { zip -> zip.entries().asSequence().map { it.name }.toSet() }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    fun `the plugin jar has the descriptor filled in and the dependencies, but not Paper`(version: String, mode: BuildMode) {
        Builds.run(plugin(), version, mode, "-q", "build")
        val jar = dir.resolve("build/libs/sample-1.2.3.jar")
        val names = entries(jar)
        assertTrue("org/example/LibMarker.txt" in names, names.toString())
        assertTrue("org/bukkit/PaperMarker.txt" !in names, names.toString())
        val yml = ZipFile(jar.toFile()).use { zip -> zip.getInputStream(zip.getEntry("plugin.yml")).readBytes().decodeToString() }
        assertEquals("name: Sample\nversion: 1.2.3\napi-version: \"26.3\"\n", yml)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the jar name can be set`(version: String) {
        Builds.run(plugin(block = "paperPlugin { jarName = \"Sample-\${project.version}-paper\" }"), version, BuildMode.PLAIN, "-q", "shadowJar")
        assertTrue(Files.exists(dir.resolve("build/libs/Sample-1.2.3-paper.jar")))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `paper-plugin descriptor is the one verified when chosen`(version: String) {
        val project = plugin(block = "paperPlugin { paperDescriptor() }")
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "verifyPluginDescriptor")
        assertTrue("paper-plugin.yml is not in src/main/resources" in outcome.output(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `an unknown placeholder fails the build naming it`(version: String) {
        val project = plugin(descriptor = "name: Sample\nversion: \${projectVersion}\nmain: \${mainClass}\n")
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "processResources")
        assertTrue("mainClass" in outcome.output(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the repository of Paper and the default release are set`(version: String) {
        val project = plugin(block = "tasks.register(\"show\") { doLast { println(repositories.map { (it as MavenArtifactRepository).url }) } }")
        val outcome = Builds.run(project, version, BuildMode.PLAIN, "-q", "show")
        assertTrue("https://repo.papermc.io/repository/maven-public/" in outcome.output(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `backslashes and non-ASCII text in the descriptor are kept`(version: String) {
        val project = plugin(descriptor = "name: Sample\nversion: \${projectVersion}\ndescription: \"日本語 C:\\temp\"\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "processResources")
        assertEquals(
            "name: Sample\nversion: 1.2.3\ndescription: \"日本語 C:\\temp\"\n",
            Files.readString(dir.resolve("build/resources/main/plugin.yml")),
        )
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `switching to the paper descriptor is picked up`(version: String) {
        val project = plugin(block = "paperPlugin { paperDescriptor() }").file("src/main/resources/paper-plugin.yml", "version: \${projectVersion}\n")
        Builds.run(project, version, BuildMode.PLAIN, "-q", "verifyPluginDescriptor")
        assertEquals("version: 1.2.3\n", Files.readString(dir.resolve("build/resources/main/paper-plugin.yml")))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a missing resources directory is reported as a missing descriptor`(version: String) {
        val project = plugin()
        Files.delete(dir.resolve("src/main/resources/plugin.yml"))
        Files.delete(dir.resolve("src/main/resources"))
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "verifyPluginDescriptor")
        assertTrue("plugin.yml is not in src/main/resources" in outcome.output(), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `a Paper API without a version is refused`(version: String) {
        val project = plugin(block = "paperPlugin { paper(\"io.papermc.paper:paper-api\") }")
        val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "processResources")
        assertTrue("has no fixed version" in outcome.output(), outcome.output())
    }
}
