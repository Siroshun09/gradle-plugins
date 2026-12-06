package dev.siroshun.gradle.plugins.paper.plugin

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Downloads the latest LuckPerms for Bukkit, so that `runServer` can test with permissions. The latest version is
 * asked of LuckPerms' metadata API each time; the jar is downloaded again only when that version changed.
 */
@DisableCachingByDefault(because = "Downloads the latest version")
abstract class DownloadLuckPerms : DefaultTask() {

    @get:Input
    abstract val metadataUrl: Property<String>

    @get:OutputFile
    abstract val jar: RegularFileProperty

    init {
        // The latest version is only known by asking.
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun download() {
        val target = jar.get().asFile.toPath()
        val record = target.resolveSibling("${target.fileName}.url")
        try {
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build().use { client ->
                val url = latestUrl(client)
                if (Files.exists(target) && Files.exists(record) && Files.readString(record) == url) {
                    return
                }
                val partial = target.resolveSibling("${target.fileName}.part")
                // A download that was cut off earlier must not leave its tail in this one.
                Files.deleteIfExists(partial)
                val response = client.send(request(url), HttpResponse.BodyHandlers.ofFile(partial))
                if (response.statusCode() != 200) {
                    Files.deleteIfExists(partial)
                    throw IOException("$url answered ${response.statusCode()}")
                }
                Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING)
                Files.writeString(record, url)
            }
        } catch (e: IOException) {
            keepOrFail(target.toFile().exists(), e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw GradleException("Downloading LuckPerms was interrupted", e)
        }
    }

    private fun keepOrFail(hasJar: Boolean, e: IOException) {
        if (!hasJar) {
            throw GradleException(
                "Could not download LuckPerms\n  ${e.message}\n  Possible solution: check the network, or drop runWithLuckPerms().", e
            )
        }
        logger.warn("Could not look up the latest LuckPerms (${e.message}); the one downloaded before is used.")
    }

    private fun latestUrl(client: HttpClient): String {
        val response = client.send(request(metadataUrl.get()), HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) {
            throw IOException("${metadataUrl.get()} answered ${response.statusCode()}")
        }
        val match = BUKKIT.find(response.body()) ?: throw IOException("${metadataUrl.get()} has no download for Bukkit")
        return match.groupValues[1].replace("\\/", "/")
    }

    private fun request(url: String): HttpRequest {
        val uri = try {
            URI.create(url)
        } catch (e: IllegalArgumentException) {
            throw GradleException("Invalid download URL\n  $url is not a URL.", e)
        }
        if (uri.scheme?.lowercase() != "https" && uri.host != "localhost" && uri.host != "127.0.0.1") {
            throw GradleException("Invalid download URL\n  $url is not https.\n  Possible solution: use an https URL.")
        }
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build()
    }

    companion object {
        const val METADATA_URL = "https://metadata.luckperms.net/data/downloads"
        private val BUKKIT = Regex("\"bukkit\"\\s*:\\s*\"([^\"]+)\"")
    }
}
