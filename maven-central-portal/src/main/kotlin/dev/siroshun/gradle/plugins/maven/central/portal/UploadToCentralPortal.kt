package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64
import java.util.UUID

/** Uploads the bundle to the Central Portal and waits until the Portal has validated it. */
@DisableCachingByDefault(because = "Uploads to a remote service")
abstract class UploadToCentralPortal : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val bundle: RegularFileProperty

    @get:Input
    abstract val baseUrl: Property<String>

    // Not inputs: a secret does not belong to the recorded state of a task.
    @get:Internal
    abstract val username: Property<String>

    @get:Internal
    abstract val password: Property<String>

    /** `AUTOMATIC` (published after validation) or `USER_MANAGED` (the Portal's default: you publish by hand). */
    @get:Input
    @get:Optional
    abstract val publishingType: Property<String>

    @get:Input
    abstract val pollInterval: Property<Duration>

    @get:Input
    abstract val validationTimeout: Property<Duration>

    @TaskAction
    fun upload() {
        val user = username.orNull
        val pass = password.orNull
        if (user.isNullOrEmpty() || pass.isNullOrEmpty()) {
            throw GradleException(
                "No credentials for the Central Portal\n" +
                    "  mavenCentralPortal.username and mavenCentralPortal.password are not set.\n" +
                    "  Possible solution: set them as Gradle properties (e.g. in ~/.gradle/gradle.properties)."
            )
        }
        val type = publishingType.orNull
        if (type != null && type !in PUBLISHING_TYPES) {
            throw GradleException(
                "Unknown publishing type\n  mavenCentralPortal.publishingType is \"$type\".\n" +
                    "  Possible solution: use AUTOMATIC or USER_MANAGED."
            )
        }
        val base = baseUrl.get().trimEnd('/')
        val uri = runCatching { URI.create(base) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        val local = uri?.host in LOCAL_HOSTS
        if (uri == null || !(scheme == "https" || (scheme == "http" && local))) {
            throw GradleException(
                "The Central Portal URL is not https\n  $base would receive the credentials unencrypted.\n" +
                    "  Possible solution: use an https:// URL (or leave mavenCentralPortal.url unset)."
            )
        }
        if (!local && uri.host != PORTAL_HOST) {
            throw GradleException(
                "The Central Portal URL is not the Portal\n  $base is not $PORTAL_HOST, so it would receive the credentials.\n" +
                    "  Possible solution: leave mavenCentralPortal.url unset."
            )
        }
        val authorization = "Bearer " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
        val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build()
        try {
            send(client, base, type, authorization)
        } finally {
            client.close()
        }
    }

    private fun send(client: HttpClient, base: String, type: String?, authorization: String) {
        val file = bundle.get().asFile.toPath()

        val boundary = "----bundle${UUID.randomUUID()}"
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"bundle\"; filename=\"${file.fileName}\"\r\n" +
            "Content-Type: application/zip\r\n\r\n"
        val query = type?.let { "?publishingType=" + URLEncoder.encode(it, Charsets.UTF_8) }.orEmpty()
        val upload = HttpRequest.newBuilder(URI.create("$base/api/v1/publisher/upload$query"))
            .timeout(Duration.ofMinutes(10))
            .header("Authorization", authorization)
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(
                HttpRequest.BodyPublishers.concat(
                    HttpRequest.BodyPublishers.ofString(head),
                    HttpRequest.BodyPublishers.ofFile(file),
                    HttpRequest.BodyPublishers.ofString("\r\n--$boundary--\r\n"),
                )
            )
            .build()
        val response = try {
            client.send(upload, HttpResponse.BodyHandlers.ofString())
        } catch (e: IOException) {
            throw GradleException(
                "The upload to the Central Portal was interrupted (${e.message})\n" +
                    "  Possible solution: the Portal may have received the bundle; check https://central.sonatype.com/publishing/deployments before running this again.",
                e,
            )
        }
        if (response.statusCode() !in 200..299) {
            val hint = if (response.statusCode() in listOf(401, 403)) {
                "check mavenCentralPortal.username and mavenCentralPortal.password"
            } else {
                "read the Portal's answer above; the bundle was not accepted"
            }
            throw GradleException(
                "Upload to the Central Portal failed (HTTP ${response.statusCode()})\n  ${response.body().trim()}\n  Possible solution: $hint."
            )
        }
        val deployment = response.body().trim()
        logger.lifecycle("Uploaded ${file.fileName} to the Central Portal (deployment $deployment)")
        waitForValidation(client, base, deployment, authorization, type == "AUTOMATIC")
    }

    private fun waitForValidation(client: HttpClient, base: String, deployment: String, authorization: String, automatic: Boolean) {
        val deadline = System.nanoTime() + validationTimeout.get().toNanos()
        var failures = 0
        while (true) {
            var state = "UNKNOWN"
            try {
                val request = HttpRequest.newBuilder(URI.create("$base/api/v1/publisher/status?id=${URLEncoder.encode(deployment, Charsets.UTF_8)}"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", authorization)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build()
                val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                val code = response.statusCode()
                if (code in 400..499 && code != 408 && code != 429) {
                    throw GradleException(
                        "The Central Portal refused the status request for deployment $deployment (HTTP $code)\n  ${response.body().trim()}\n" +
                            "  Possible solution: check the deployment on https://central.sonatype.com/publishing/deployments."
                    )
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                failures = 0
                state = STATE.find(response.body())?.groupValues?.get(1) ?: "UNKNOWN"
                when {
                    state == "FAILED" -> throw GradleException(
                        "The Central Portal rejected deployment $deployment\n  ${response.body().trim()}\n" +
                            "  Possible solution: fix what the Portal lists, then run it again (a rejected deployment can be dropped on https://central.sonatype.com/publishing/deployments)."
                    )
                    // With AUTOMATIC the deployment is only done when it is published; VALIDATED/PUBLISHING can still fail.
                    automatic && state == "PUBLISHED" -> return done(deployment, state)
                    !automatic && state in setOf("VALIDATED", "PUBLISHING", "PUBLISHED") -> return done(deployment, state)
                }
            } catch (e: IOException) {
                // A network blip while waiting must not turn an accepted upload into a failed build at once.
                if (++failures >= MAX_CONSECUTIVE_FAILURES) {
                    throw GradleException(
                        "Could not read the status of deployment $deployment ($failures failures in a row: ${e.message})\n" +
                            "  Possible solution: the upload was accepted; check the deployment on https://central.sonatype.com/publishing/deployments before running this again.",
                        e,
                    )
                }
            }
            if (System.nanoTime() > deadline) {
                throw GradleException(
                    "Deployment $deployment is still $state after ${validationTimeout.get().toMinutes()} minutes\n" +
                        "  Possible solution: the upload was accepted; check the deployment on https://central.sonatype.com/publishing/deployments."
                )
            }
            Thread.sleep(pollInterval.get().toMillis())
        }
    }

    private fun done(deployment: String, state: String) = logger.lifecycle("Deployment $deployment: $state")

    private companion object {
        val STATE = Regex("\"deploymentState\"\\s*:\\s*\"([A-Z_]+)\"")
        val PUBLISHING_TYPES = setOf("AUTOMATIC", "USER_MANAGED")
        val LOCAL_HOSTS = setOf("127.0.0.1", "localhost")
        const val PORTAL_HOST = "central.sonatype.com"
        const val MAX_CONSECUTIVE_FAILURES = 3
    }
}
