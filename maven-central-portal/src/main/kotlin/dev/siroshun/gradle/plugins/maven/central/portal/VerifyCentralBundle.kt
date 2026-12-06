package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Checks what Maven Central's validation would reject, before anything is uploaded: for every published module
 * the jar, its sources and javadoc jars and the POM must be there, and every file must be signed. Snapshots are
 * refused here too, by the version of what was staged, whatever the version of the project that bundles.
 */
@DisableCachingByDefault(because = "Only checks its inputs")
abstract class VerifyCentralBundle : DefaultTask() {

    /** The staging directories (Maven repository layouts) of the modules. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val stagingDirectories: ConfigurableFileCollection

    /** How many modules were asked for; fewer staged ones means a module does not publish. */
    @get:Input
    abstract val declaredModules: Property<Int>

    @TaskAction
    fun verify() {
        val problems = mutableListOf<String>()
        var poms = 0
        stagingDirectories.files.forEach { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "pom" }.forEach { pom ->
                poms++
                problems += check(dir, pom)
            }
        }
        if (poms == 0) {
            problems += "nothing is staged.\n  Possible solution: apply maven-publication to the modules and list them in centralPortal { modules(...) }."
        } else if (stagingDirectories.files.size < declaredModules.get()) {
            problems += "${declaredModules.get()} modules are listed, but only ${stagingDirectories.files.size} publish.\n" +
                "  Possible solution: apply maven-publication (and a Java plugin) in every module of centralPortal { modules(...) }."
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Invalid Central bundle\n" + problems.joinToString("\n") { "  $it" })
        }
    }

    private fun check(root: File, pom: File): List<String> {
        val base = pom.name.removeSuffix(".pom")
        val dir = pom.parentFile
        return buildList {
            if (dir.name.endsWith("-SNAPSHOT")) {
                add("${rel(root, dir)} is a snapshot, and snapshots cannot be uploaded to the Central Portal.\n  Possible solution: release a version without -SNAPSHOT.")
            }
            listOf("$base.pom", "$base.jar", "$base-sources.jar", "$base-javadoc.jar").forEach { name ->
                if (!File(dir, name).exists()) {
                    add("${rel(root, dir)}/$name is missing.\n  Possible solution: Maven Central requires the jar, the sources jar, the javadoc jar and the POM; publish through maven-publication.")
                }
            }
            // Every file that is not a signature or a checksum must be signed (also e.g. the .module metadata).
            dir.listFiles().orEmpty().filter { it.isFile && it.extension !in UNSIGNED_EXTENSIONS }.sortedBy { it.name }.forEach { file ->
                if (!File(dir, file.name + ".asc").exists()) {
                    add("${rel(root, dir)}/${file.name} is not signed.\n  Possible solution: set signing.gnupg.keyName (and the other signing.gnupg.* properties) so that maven-publication signs.")
                }
            }
        }
    }

    private fun rel(root: File, file: File) = file.relativeTo(root).path

    private companion object {
        val UNSIGNED_EXTENSIONS = setOf("asc", "md5", "sha1", "sha256", "sha512")
    }
}
