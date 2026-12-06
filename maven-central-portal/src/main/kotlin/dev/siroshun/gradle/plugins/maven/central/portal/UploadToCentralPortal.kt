package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.net.URI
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

    @get:Input
    @get:Optional
    abstract val username: Property<String>

    @get:Input
    @get:Optional
    abstract val password: Property<String>

    /** `AUTOMATIC` (published after validation) or `USER_MANAGED` (the Portal's default: you publish by hand). */
    @get:Input
    @get:Optional
    abstract val publishingType: Property<String>

    @get:Input
    abstract val pollInterval: Property<Duration>

    @get:Input
    abstract val validationTimeout: Property<Duration>

    private val client: HttpClient get() = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build()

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
        val authorization = "Bearer " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
        val file = bundle.get().asFile.toPath()

        val boundary = "----bundle${UUID.randomUUID()}"
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"bundle\"; filename=\"${file.fileName}\"\r\n" +
            "Content-Type: application/zip\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val query = publishingType.orNull?.let { "?publishingType=$it" }.orEmpty()
        val upload = HttpRequest.newBuilder(URI.create("${baseUrl.get()}/api/v1/publisher/upload$query"))
            .header("Authorization", authorization)
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(
                HttpRequest.BodyPublishers.concat(
                    HttpRequest.BodyPublishers.ofString(head),
                    HttpRequest.BodyPublishers.ofFile(file),
                    HttpRequest.BodyPublishers.ofString(tail),
                )
            )
            .build()
        val response = client.send(upload, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw GradleException(
                "Upload to the Central Portal failed (HTTP ${response.statusCode()})\n  ${response.body().trim()}\n" +
                    "  Possible solution: check mavenCentralPortal.username and mavenCentralPortal.password."
            )
        }
        val deployment = response.body().trim()
        logger.lifecycle("Uploaded ${file.fileName} to the Central Portal (deployment $deployment)")
        waitForValidation(deployment, authorization)
    }

    private fun waitForValidation(deployment: String, authorization: String) {
        val deadline = System.nanoTime() + validationTimeout.get().toNanos()
        while (true) {
            val status = HttpRequest.newBuilder(URI.create("${baseUrl.get()}/api/v1/publisher/status?id=$deployment"))
                .header("Authorization", authorization)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build()
            val body = client.send(status, HttpResponse.BodyHandlers.ofString()).body()
            val state = STATE.find(body)?.groupValues?.get(1) ?: "UNKNOWN"
            when (state) {
                "FAILED" -> throw GradleException("The Central Portal rejected deployment $deployment\n  $body")
                "VALIDATED", "PUBLISHING", "PUBLISHED" -> {
                    logger.lifecycle("Deployment $deployment: $state")
                    return
                }
            }
            if (System.nanoTime() > deadline) {
                throw GradleException(
                    "Deployment $deployment is still $state after ${validationTimeout.get().toMinutes()} minutes\n" +
                        "  Possible solution: check its status on https://central.sonatype.com/publishing/deployments."
                )
            }
            Thread.sleep(pollInterval.get().toMillis())
        }
    }

    private companion object {
        val STATE = Regex("\"deploymentState\"\\s*:\\s*\"([A-Z_]+)\"")
    }
}
