package dev.siroshun.gradle.plugins.paper.plugin

import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import dev.siroshun.gradle.plugins.testkit.StubRepository
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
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

    private fun plugin(paperVersion: String = "26.3.build.0-test", descriptor: String = "name: Sample\nversion: \${projectVersion}\napi-version: \"\${minecraftVersion}\"\n", block: String = ""): SampleProject {
        val repo = dir.resolve("stub-repo")
        StubRepository.add(repo, "io.papermc.paper", "paper-api", "26.3.build.0-test", "org/bukkit/PaperMarker.txt")
        StubRepository.add(repo, "org.example", "lib", "1.0", "org/example/LibMarker.txt")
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
                paperPlugin { paper("io.papermc.paper:paper-api:$paperVersion") }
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
    fun `the repository of Paper is added`(version: String) {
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

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `runServer takes the Minecraft version from Paper`(version: String) {
        val project = plugin(
            block = "tasks.register(\"show\") { val v = tasks.named<xyz.jpenilla.runpaper.task.RunServer>(\"runServer\").flatMap { it.version }; doLast { println(\"version=\" + v.get()) } }",
        )
        assertTrue("version=26.3" in Builds.run(project, version, BuildMode.PLAIN, "-q", "show").output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `LuckPerms is downloaded for runServer only when asked`(version: String) {
        val without = Builds.run(plugin(), version, BuildMode.PLAIN, "runServer", "--dry-run").output()
        assertTrue(":downloadLuckPerms" !in without, without)
        val with = Builds.run(plugin(block = "paperPlugin { runWithLuckPerms() }"), version, BuildMode.PLAIN, "runServer", "--dry-run").output()
        assertTrue(":downloadLuckPerms" in with, with)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the latest LuckPerms is downloaded once per version and kept when offline`(version: String) {
        var jarContent = "v1"
        var metadataOk = true
        var jarOk = true
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/metadata") { exchange ->
            if (!metadataOk) {
                exchange.sendResponseHeaders(503, -1)
            } else {
                val body = "{\"downloads\":{\"bukkit\":\"http:\\/\\/127.0.0.1:${server.address.port}\\/LuckPerms-Bukkit-$jarContent.jar\"}}".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.createContext("/") { exchange ->
            if (!jarOk) {
                exchange.sendResponseHeaders(503, -1)
                return@createContext
            }
            val body = exchange.requestURI.path.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val project = plugin(
                block = "tasks.named<dev.siroshun.gradle.plugins.paper.plugin.DownloadLuckPerms>(\"downloadLuckPerms\") { metadataUrl.set(\"http://127.0.0.1:${server.address.port}/metadata\") }",
            )
            val jar = dir.resolve("build/run-plugins/LuckPerms.jar")
            Builds.run(project, version, BuildMode.PLAIN, "-q", "downloadLuckPerms")
            assertEquals("/LuckPerms-Bukkit-v1.jar", Files.readString(jar))
            jarContent = "v2"
            Builds.run(project, version, BuildMode.PLAIN, "-q", "downloadLuckPerms")
            assertEquals("/LuckPerms-Bukkit-v2.jar", Files.readString(jar))
            jarOk = false
            jarContent = "v3"
            Builds.run(project, version, BuildMode.PLAIN, "downloadLuckPerms")
            assertEquals("/LuckPerms-Bukkit-v2.jar", Files.readString(jar))
            metadataOk = false
            Builds.run(project, version, BuildMode.PLAIN, "downloadLuckPerms")
            assertEquals("/LuckPerms-Bukkit-v2.jar", Files.readString(jar))
            Files.delete(jar)
            val outcome = Builds.runAndFail(project, version, BuildMode.PLAIN, "-q", "downloadLuckPerms")
            assertTrue("Could not download LuckPerms" in outcome.output(), outcome.output())
        } finally {
            server.stop(0)
        }
    }

    // paperweight resolves the dev bundle of the Paper version as soon as it is applied (run-paper asks for it), so
    // these tests use a real Paper version: the first run downloads the dev bundle.
    private fun serverDependencyConfigurations(version: String, call: String): String {
        val project = plugin(
            paperVersion = "26.3.build.273-stable",
            block = """
                paperPlugin { $call }
                tasks.register("show") {
                    val to = project.extensions.findByName("paperweight")?.let { (it as io.papermc.paperweight.userdev.PaperweightUserExtension).addServerDependencyTo.map { c -> c.map { it.name }.sorted() } }
                    doLast { println("paperweight=" + (to?.orNull ?: "not applied")) }
                }
            """.trimIndent(),
        )
        return Builds.run(project, version, BuildMode.PLAIN, "-q", "show").lines().single { it.startsWith("paperweight=") }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `paperweight is applied only when the internals are asked for`(version: String) {
        assertEquals("paperweight=not applied", serverDependencyConfigurations(version, ""))
        assertTrue("compileOnly" in serverDependencyConfigurations(version, "internals()"))
        assertEquals("paperweight=[testImplementation]", serverDependencyConfigurations(version, "internalsInTests()"))
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    fun `the internals calls are checked`(version: String) {
        val conflicting = plugin(block = "paperPlugin { internals(); internalsInTests() }")
        assertTrue("call only one of internals() and internalsInTests()" in Builds.runAndFail(conflicting, version, BuildMode.PLAIN, "-q", "help").output())
        val before = plugin().file(
            "build.gradle.kts",
            "plugins { id(\"dev.siroshun.gradle.plugins.paper-plugin\") }\njdk { release = ${Runtime.version().feature()} }\npaperPlugin { internals() }\n",
        )
        assertTrue("call paper(...) before internals()" in Builds.runAndFail(before, version, BuildMode.PLAIN, "-q", "help").output())
    }
}
