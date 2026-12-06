package dev.siroshun.gradle.plugins.jcommon

import javax.inject.Inject
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService

/** The `jdk { }` block. See [JdkPlan] for the meaning of each value. */
abstract class JdkExtension @Inject constructor(private val project: Project) {

    /** `--release` of javac: the lowest Java version the artifact supports. Required. */
    abstract val release: Property<Int>

    /** JDKs to run the tests on. Empty means only [release]. Use [testOn] to set. */
    abstract val testJdks: ListProperty<Int>

    /** Adds JDKs to run the tests on; calls add up, they do not replace earlier ones. */
    fun testOn(vararg versions: Int) {
        testJdks.addAll(versions.toList())
        versions.distinct().forEach(::registerTestTask)
    }

    // Registered for every JDK asked for: which one is the build JDK (the highest, which the default `test` task runs
    // on) is known only when all the calls are made, and `check` is wired to the others at that time.
    private fun registerTestTask(version: Int) {
        if (project.tasks.names.contains("testOn$version")) {
            return
        }
        val test = project.extensions.getByType(JavaPluginExtension::class.java).sourceSets.named("test")
        val toolchains = project.extensions.getByType(JavaToolchainService::class.java)
        project.tasks.register("testOn$version", Test::class.java) {
            group = "verification"
            description = "Runs the tests on JDK $version."
            testClassesDirs = test.get().output.classesDirs
            classpath = test.get().runtimeClasspath
            javaLauncher.set(toolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(version)) })
        }
    }
}
