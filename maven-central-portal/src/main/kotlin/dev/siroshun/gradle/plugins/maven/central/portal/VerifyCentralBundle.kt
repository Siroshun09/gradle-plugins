package dev.siroshun.gradle.plugins.maven.central.portal

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Checks what Maven Central's validation would reject, before anything is uploaded: for every published module
 * the jar, its sources and javadoc jars and the POM must be there, and every file must be signed.
 */
@DisableCachingByDefault(because = "Only checks its inputs")
abstract class VerifyCentralBundle : DefaultTask() {

    /** The staging directories (Maven repository layouts) of the modules. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val stagingDirectories: ConfigurableFileCollection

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
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Invalid Central bundle\n" + problems.joinToString("\n") { "  $it" })
        }
    }

    private fun check(root: File, pom: File): List<String> {
        val base = pom.name.removeSuffix(".pom")
        val dir = pom.parentFile
        val expected = listOf("$base.pom", "$base.jar", "$base-sources.jar", "$base-javadoc.jar")
        return buildList {
            expected.forEach { name ->
                if (!File(dir, name).exists()) {
                    add("${rel(root, dir)}/$name is missing.\n  Possible solution: Maven Central requires the jar, the sources jar, the javadoc jar and the POM; publish through maven-publication.")
                } else if (!File(dir, "$name.asc").exists()) {
                    add("${rel(root, dir)}/$name is not signed.\n  Possible solution: set signing.gnupg.keyName (and the other signing.gnupg.* properties) so that maven-publication signs.")
                }
            }
        }
    }

    private fun rel(root: File, file: File) = file.relativeTo(root).path
}
