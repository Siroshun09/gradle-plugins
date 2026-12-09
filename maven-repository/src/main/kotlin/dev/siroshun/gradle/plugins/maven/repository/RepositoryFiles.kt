package dev.siroshun.gradle.plugins.maven.repository

import java.io.File
import java.security.MessageDigest
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** What collecting needs beyond copying: the files of a version are replaced as a set, and the version index lists every version. */
internal object RepositoryFiles {

    /** The version directories (relative paths) that the staging directories hold: the parents of the POMs. */
    fun stagedVersions(stagingDirectories: Collection<File>): Set<String> =
        stagingDirectories.filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "pom" }.map { it.parentFile.relativeTo(root).invariantSeparatorsPath }.toList()
        }.toSet()

    fun deleteVersions(directory: File, versions: Set<String>) {
        versions.forEach { directory.resolve(it).deleteRecursively() }
    }

    /** Rewrites `maven-metadata.xml` of the artifacts of [versions] so that it lists all the versions in the directory. */
    fun writeVersionIndexes(directory: File, versions: Set<String>) {
        versions.mapNotNull { File(directory, it).parentFile }.toSet().forEach { artifactDir ->
            val artifact = artifactDir.name
            // A snapshot's POM is named with a timestamp, so any POM makes a directory a version.
            val versions = artifactDir.listFiles { f -> f.isDirectory && f.listFiles { p -> p.extension == "pom" }.orEmpty().isNotEmpty() }
                ?.map { it.name }?.sortedWith(VERSION_ORDER) ?: return@forEach
            if (versions.isEmpty()) return@forEach
            val group = artifactDir.parentFile.relativeTo(directory).invariantSeparatorsPath.replace('/', '.')
            val release = versions.lastOrNull { !it.endsWith("-SNAPSHOT") }
            val xml = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("<metadata>")
                appendLine("  <groupId>$group</groupId>")
                appendLine("  <artifactId>$artifact</artifactId>")
                appendLine("  <versioning>")
                appendLine("    <latest>${versions.last()}</latest>")
                if (release != null) appendLine("    <release>$release</release>")
                appendLine("    <versions>")
                versions.forEach { appendLine("      <version>$it</version>") }
                appendLine("    </versions>")
                appendLine("    <lastUpdated>${ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))}</lastUpdated>")
                appendLine("  </versioning>")
                appendLine("</metadata>")
            }
            val file = File(artifactDir, "maven-metadata.xml")
            // The checksums that were copied belong to a metadata file that is replaced.
            artifactDir.listFiles { f -> f.name.startsWith("maven-metadata.xml.") }?.forEach { it.delete() }
            file.writeText(xml)
            mapOf("md5" to "MD5", "sha1" to "SHA-1").forEach { (ext, algorithm) ->
                File(artifactDir, "maven-metadata.xml.$ext").writeText(MessageDigest.getInstance(algorithm).digest(xml.toByteArray()).joinToString("") { "%02x".format(it) })
            }
        }
    }

    // Numbers by value; a version with a qualifier (-rc1, -SNAPSHOT) is before the release it precedes.
    internal val VERSION_ORDER = Comparator<String> { a, b ->
        val (x, qx) = split(a)
        val (y, qy) = split(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { "0" }
            val q = y.getOrElse(i) { "0" }
            val c = compareSegments(p, q)
            if (c != 0) return@Comparator c
        }
        when {
            qx == qy -> 0
            qx.isEmpty() -> 1
            qy.isEmpty() -> -1
            else -> qx.compareTo(qy)
        }
    }

    private fun split(version: String): Pair<List<String>, String> {
        val dash = version.indexOf('-')
        val base = if (dash < 0) version else version.substring(0, dash)
        return base.split('.') to if (dash < 0) "" else version.substring(dash + 1)
    }

    private fun compareSegments(p: String, q: String): Int {
        val m = p.toBigIntegerOrNull()
        val n = q.toBigIntegerOrNull()
        return when {
            m != null && n != null -> m.compareTo(n)
            m != null -> 1 // a number is after a word
            n != null -> -1
            else -> p.compareTo(q)
        }
    }
}
