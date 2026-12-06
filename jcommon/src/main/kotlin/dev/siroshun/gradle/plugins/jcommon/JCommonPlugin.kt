package dev.siroshun.gradle.plugins.jcommon

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType

/**
 * The base of every project type: applies the Java plugin and the JDK model (`jdk { }`).
 *
 * The default `test` task runs on the build JDK; every other JDK in `testOn(...)` gets a `testOn<N>` task
 * that `check` depends on, while `quick` runs only the default `test`.
 */
abstract class JCommonPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JavaPlugin::class.java)
        val jdk = target.extensions.create("jdk", JdkExtension::class.java)

        val plan = target.provider {
            try {
                JdkPlan.of(jdk.release.orNull, jdk.testJdks.get())
            } catch (e: InvalidConfigurationException) {
                throw GradleException(e.message ?: "Invalid JDK configuration", e)
            }
        }

        target.extensions.getByType<JavaPluginExtension>().toolchain.languageVersion
            .set(plan.map { JavaLanguageVersion.of(it.buildJdk) })
        target.tasks.withType<JavaCompile>().configureEach {
            options.release.set(plan.map { it.release })
            options.encoding = "UTF-8"
        }
        target.tasks.withType<Javadoc>().configureEach { options.encoding = "UTF-8" }
        // Every test task, including the testOn<N> ones, runs JUnit Platform. Anything else a project sets on its
        // tests belongs in tasks.withType<Test> so that it applies to all of them.
        target.tasks.withType<Test>().configureEach { useJUnitPlatform() }

        target.tasks.register("quick") {
            group = "verification"
            description = "Compiles and runs the tests on the build JDK only."
            dependsOn("classes", "testClasses", "test")
        }

        target.afterEvaluate {
            val toolchains = extensions.getByType<JavaToolchainService>()
            val defaultTest = tasks.named<Test>("test")
            plan.get().extraTestJdks.forEach { version ->
                val testOn = tasks.register<Test>("testOn$version") {
                    group = "verification"
                    description = "Runs the tests on JDK $version."
                    testClassesDirs = defaultTest.get().testClassesDirs
                    classpath = defaultTest.get().classpath
                    javaLauncher.set(toolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(version)) })
                }
                tasks.named("check") { dependsOn(testOn) }
            }
            // Fail at configuration time on a wrong jdk { } block, not in the middle of a build.
            plan.get()
        }
    }
}
