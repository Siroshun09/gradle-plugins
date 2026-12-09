package dev.siroshun.gradle.plugins.maven.repository

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RepositoryFilesTest {

    @TempDir
    lateinit var dir: Path

    private fun sorted(vararg versions: String) = versions.toList().sortedWith(RepositoryFiles.VERSION_ORDER)

    @Test
    fun `versions are ordered by number, and a qualifier is before its release`() {
        assertEquals(listOf("1.9", "1.10"), sorted("1.10", "1.9"))
        assertEquals(listOf("1.0.0-rc1", "1.0.0"), sorted("1.0.0", "1.0.0-rc1"))
        assertEquals(listOf("2.0.0-beta.1", "2.0.0-beta.2", "2.0.0"), sorted("2.0.0", "2.0.0-beta.2", "2.0.0-beta.1"))
        assertEquals(listOf("1.1.0-SNAPSHOT", "1.1.0"), sorted("1.1.0", "1.1.0-SNAPSHOT"))
        assertEquals(listOf("1.0", "1.0.1"), sorted("1.0.1", "1.0"))
        assertEquals(3, sorted("1..2", "1.0", "1.0-").size) // odd versions do not throw
    }

    @Test
    fun `the index lists every version, names the release, and has checksums`() {
        listOf("1.0.0", "1.1.0-SNAPSHOT", "1.0.0-rc1").forEach { v ->
            val d = dir.resolve("com/example/a/$v")
            Files.createDirectories(d)
            Files.writeString(d.resolve("a-$v.pom"), "<project/>")
        }
        Files.writeString(dir.resolve("com/example/a/maven-metadata.xml.sha256"), "stale")
        RepositoryFiles.writeVersionIndexes(dir.toFile(), setOf("com/example/a/1.0.0"))
        val xml = Files.readString(dir.resolve("com/example/a/maven-metadata.xml"))
        assertTrue("<groupId>com.example</groupId>" in xml && "<artifactId>a</artifactId>" in xml, xml)
        assertTrue("<latest>1.1.0-SNAPSHOT</latest>" in xml && "<release>1.0.0</release>" in xml, xml)
        assertTrue(xml.indexOf("1.0.0-rc1") < xml.indexOf("<version>1.0.0<"), xml)
        assertEquals(32, Files.readString(dir.resolve("com/example/a/maven-metadata.xml.md5")).length)
        assertEquals(40, Files.readString(dir.resolve("com/example/a/maven-metadata.xml.sha1")).length)
        assertTrue(!Files.exists(dir.resolve("com/example/a/maven-metadata.xml.sha256")))
    }
}
