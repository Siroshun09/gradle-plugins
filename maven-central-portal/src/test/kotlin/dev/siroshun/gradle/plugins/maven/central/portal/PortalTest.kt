package dev.siroshun.gradle.plugins.maven.central.portal

import com.sun.net.httpserver.HttpServer
import dev.siroshun.gradle.plugins.testkit.BuildMode
import dev.siroshun.gradle.plugins.testkit.Builds
import dev.siroshun.gradle.plugins.testkit.GradleVersions
import dev.siroshun.gradle.plugins.testkit.SampleProject
import dev.siroshun.gradle.plugins.testkit.ThrowawayGpgKey
import java.net.InetSocketAddress
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipFile
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

/** The Central bundle and upload as a user sees them, against a fake Portal. */
class PortalTest {

    @TempDir
    lateinit var dir: Path

    private var server: HttpServer? = null
    private val requests = CopyOnWriteArrayList<String>()


    @AfterEach
    fun stop() {
        server?.stop(0)
    }

    private val publication = """
        publication {
            description = "Does X."
            github("example/lib")
            apache2()
            developer("someone")
        }
    """.trimIndent()

    private fun source(name: String) = "/** Greets. */\npublic final class $name {\n    private $name() {}\n}\n"

    private fun singleModule(version: String = "1.0.0"): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"lib\"\n")
        .file(
            "build.gradle.kts",
            """
            import dev.siroshun.gradle.plugins.maven.central.portal.UploadToCentralPortal
            import java.time.Duration

            plugins {
                `java-library`
                id("dev.siroshun.gradle.plugins.maven-publication")
                id("dev.siroshun.gradle.plugins.maven-central-portal")
            }
            group = "com.example"
            version = "$version"
            $publication
            tasks.named<UploadToCentralPortal>("uploadToMavenCentralPortal") {
                pollInterval = Duration.ofMillis(10)
                validationTimeout = Duration.ofSeconds(2)
            }
            """.trimIndent(),
        )
        .file("src/main/java/Lib.java", source("Lib"))

    private fun twoModules(moduleVersion: String = "1.0.0", listed: String = "\":a\", \":b\""): SampleProject = SampleProject(dir)
        .file("settings.gradle.kts", "rootProject.name = \"repo\"\ninclude(\"a\", \"b\", \"docs\")\n")
        .file(
            "build.gradle.kts",
            "plugins { id(\"dev.siroshun.gradle.plugins.maven-central-portal\") }\n" +
                "centralPortal { modules($listed) }\n",
        )
        .file("docs/build.gradle.kts", "plugins { base }\n") // a module that does not publish
        .also { project ->
            listOf("a", "b").forEach {
                project.file(
                    "$it/build.gradle.kts",
                    "plugins { `java-library`; id(\"dev.siroshun.gradle.plugins.maven-publication\") }\n" +
                        "group = \"com.example\"\nversion = \"$moduleVersion\"\n$publication\n",
                )
                project.file("$it/src/main/java/${it.uppercase()}.java", source(it.uppercase()))
            }
        }

    /** A Portal that answers the upload with a deployment id and the statuses in [states] in turn. */
    private fun portal(states: List<String>, uploadStatus: Int = 201): String {
        val remaining = states.toMutableList()
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/api/v1/publisher/upload") { ex ->
            val body = ex.requestBody.readBytes()
            requests += "upload ${ex.requestURI.rawQuery} ${ex.requestHeaders.getFirst("Authorization")} bundle=${String(body, Charsets.ISO_8859_1).contains("name=\"bundle\"")}"
            val reply = (if (uploadStatus in 200..299) "deployment-1" else "bad credentials").toByteArray()
            ex.sendResponseHeaders(uploadStatus, reply.size.toLong())
            ex.responseBody.use { it.write(reply) }
        }
        s.createContext("/api/v1/publisher/status") { ex ->
            val state = synchronized(remaining) { if (remaining.size > 1) remaining.removeAt(0) else remaining[0] }
            if (state.startsWith("HTTP")) {
                ex.sendResponseHeaders(state.removePrefix("HTTP").toInt(), -1)
                ex.close()
                return@createContext
            }
            val reply = "{\"deploymentId\":\"deployment-1\",\"deploymentState\":\"$state\",\"errors\":{\"pkg\":[\"something is wrong\"]}}".toByteArray()
            ex.sendResponseHeaders(200, reply.size.toLong())
            ex.responseBody.use { it.write(reply) }
        }
        s.start()
        server = s
        return "http://127.0.0.1:${s.address.port}"
    }

    private fun upload(url: String) = arrayOf(
        "-Prelease", "-PmavenCentralPortal.url=$url",
        "-PmavenCentralPortal.username=user", "-PmavenCentralPortal.password=secret", "-PmavenCentralPortal.publishingType=AUTOMATIC",
    )

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `the bundle holds every signed module`(version: String, mode: BuildMode) {
        ThrowawayGpgKey.create().use { key ->
            Builds.run(twoModules(), version, mode, "-q", "bundleForCentral", *key.gradleArguments().toTypedArray())
        }
        ZipFile(dir.resolve("build/central/repo-central-bundle.zip").toFile()).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            listOf("a", "b").forEach { m ->
                listOf("jar", "pom", "jar.asc", "pom.asc").forEach { ext ->
                    assertTrue("com/example/$m/1.0.0/$m-1.0.0.$ext" in names, "$m-1.0.0.$ext is missing from $names")
                }
                assertTrue("com/example/$m/1.0.0/$m-1.0.0-sources.jar.asc" in names, names.toString())
                assertTrue("com/example/$m/1.0.0/$m-1.0.0-javadoc.jar.asc" in names, names.toString())
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `unsigned artifacts are refused before anything is bundled`(version: String) {
        val outcome = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "bundleForCentral")
        assertTrue(outcome.output().contains("lib-1.0.0.jar is not signed."), outcome.output())
        assertTrue(outcome.output().contains("Possible solution: set signing.gnupg.keyName"), outcome.output())
        assertFalse(dir.resolve("build/central").toFile().exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a snapshot is never uploaded, whatever the version of the project that bundles`(version: String) {
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(twoModules(moduleVersion = "1.0.0-SNAPSHOT"), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload("http://127.0.0.1:1"), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("is a snapshot, and snapshots cannot be uploaded"), outcome.output())
        assertFalse(dir.resolve("build/central").toFile().exists(), "a snapshot was bundled")
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a root that publishes is counted once, however often it is listed`(version: String) {
        val project = twoModules(listed = "\":a\"")
            .file("settings.gradle.kts", "rootProject.name = \"repo\"\ninclude(\"a\", \"b\", \"docs\")\n")
            .file(
                "build.gradle.kts",
                "plugins { `java-library`; id(\"dev.siroshun.gradle.plugins.maven-central-portal\"); id(\"dev.siroshun.gradle.plugins.maven-publication\") }\n" +
                    "group = \"com.example\"\nversion = \"1.0.0\"\n$publication\n" +
                    "centralPortal { modules(\":\", \":a\", \":a\") }\n",
            )
            .file("src/main/java/Root.java", source("Root"))
        ThrowawayGpgKey.create().use { key ->
            Builds.run(project, version, BuildMode.PLAIN, "-q", "bundleForCentral", *key.gradleArguments().toTypedArray())
        }
        assertTrue(dir.resolve("build/central/repo-central-bundle.zip").toFile().exists())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a listed module that does not publish is reported`(version: String) {
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(twoModules(listed = "\":a\", \":docs\""), version, BuildMode.PLAIN, "-q", "bundleForCentral", *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("2 modules are listed, but only 1 publish."), outcome.output())
        assertTrue(outcome.output().contains("apply maven-publication"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `-Prelease=false is not a release`(version: String) {
        val outcome = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", "-Prelease=false")
        assertTrue(outcome.output().contains("Possible solution: run it with -Prelease."), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a URL that is not https is refused, also when its user name looks local`(version: String) {
        ThrowawayGpgKey.create().use { key ->
            listOf("http://central.example.com", "http://localhost:1@evil.example").forEach { url ->
                val outcome = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
                assertTrue(outcome.output().contains("The Central Portal URL is not https"), "$url:\n${outcome.output()}")
            }
            // https, but not the Portal: the credentials would go to someone else.
            val other = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload("https://central.example.com"), *key.gradleArguments().toTypedArray())
            assertTrue(other.output().contains("The Central Portal URL is not the Portal"), other.output())
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `an upload the Portal does not accept is not blamed on the credentials`(version: String) {
        val url = portal(listOf("PUBLISHED"), uploadStatus = 400)
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Upload to the Central Portal failed (HTTP 400)"), outcome.output())
        assertFalse(outcome.output().contains("check mavenCentralPortal.username"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `an upload needs an explicit release`(version: String) {
        val outcome = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal")
        assertTrue(outcome.output().contains("Possible solution: run it with -Prelease."), outcome.output())
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#matrix")
    fun `a signed single module is uploaded and the validation is awaited`(version: String, mode: BuildMode) {
        val url = portal(listOf("PENDING", "VALIDATING", "PUBLISHING", "PUBLISHED"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.run(singleModule(), version, mode, "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Uploaded lib-central-bundle.zip to the Central Portal (deployment deployment-1)"), outcome.output())
        assertTrue(outcome.output().contains("Deployment deployment-1: PUBLISHED"), outcome.output())
        val expectedToken = java.util.Base64.getEncoder().encodeToString("user:secret".toByteArray())
        assertEquals(listOf("upload publishingType=AUTOMATIC Bearer $expectedToken bundle=true"), requests.toList())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a rejected deployment fails the build with the Portal's reasons`(version: String) {
        val url = portal(listOf("VALIDATING", "FAILED"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("The Central Portal rejected deployment deployment-1"), outcome.output())
        assertTrue(outcome.output().contains("something is wrong"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `refused credentials are reported with the Portal's answer`(version: String) {
        val url = portal(listOf("PUBLISHED"), uploadStatus = 401)
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Upload to the Central Portal failed (HTTP 401)"), outcome.output())
        assertTrue(outcome.output().contains("bad credentials"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `missing credentials say which properties to set`(version: String) {
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", "-Prelease", *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("mavenCentralPortal.username and mavenCentralPortal.password are not set."), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `without a publishing type the Portal's default is done at VALIDATED`(version: String) {
        val url = portal(listOf("VALIDATING", "VALIDATED"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.run(singleModule(), version, BuildMode.PLAIN, "uploadToMavenCentralPortal", *upload(url).filterNot { it.contains("publishingType") }.toTypedArray(), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Deployment deployment-1: VALIDATED"), outcome.output())
        assertEquals(listOf("upload null Bearer ${java.util.Base64.getEncoder().encodeToString("user:secret".toByteArray())} bundle=true"), requests.toList())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a transient answer while waiting does not fail an accepted upload`(version: String) {
        val url = portal(listOf("HTTP503", "HTTP429", "VALIDATING", "PUBLISHED"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.run(singleModule(), version, BuildMode.PLAIN, "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Deployment deployment-1: PUBLISHED"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a status request the Portal refuses fails at once with its answer`(version: String) {
        val url = portal(listOf("HTTP404"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("refused the status request for deployment deployment-1 (HTTP 404)"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `a deployment that never finishes validating ends with where to look`(version: String) {
        val url = portal(listOf("VALIDATING"))
        val outcome = ThrowawayGpgKey.create().use { key ->
            Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", *upload(url), *key.gradleArguments().toTypedArray())
        }
        assertTrue(outcome.output().contains("Deployment deployment-1 is still VALIDATING"), outcome.output())
        assertTrue(outcome.output().contains("the upload was accepted"), outcome.output())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dev.siroshun.gradle.plugins.testkit.GradleVersions#versions")
    fun `an unknown -Prelease value is not taken as a release`(version: String) {
        val outcome = Builds.runAndFail(singleModule(), version, BuildMode.PLAIN, "-q", "uploadToMavenCentralPortal", "-Prelease=0")
        assertTrue(outcome.output().contains("Unknown value of -Prelease"), outcome.output())
    }
}
