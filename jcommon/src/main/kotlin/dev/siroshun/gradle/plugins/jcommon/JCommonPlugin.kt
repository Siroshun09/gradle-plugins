package dev.siroshun.gradle.plugins.jcommon

import com.diffplug.gradle.spotless.SpotlessExtension
import com.diffplug.gradle.spotless.SpotlessPlugin
import com.diffplug.spotless.LineEnding
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.api.tasks.testing.Test
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType

/**
 * The base of every project type: applies the Java plugin, the JDK model (`jdk { }`) and `tests { }`.
 *
 * The default `test` task runs on the build JDK; every other JDK in `testOn(...)` gets a `testOn<N>` task
 * that `check` depends on, while `quick` runs only the default `test`.
 */
abstract class JCommonPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        target.plugins.apply(JavaPlugin::class.java)
        val jdk = target.extensions.create("jdk", JdkExtension::class.java)
        target.extensions.create("tests", TestsExtension::class.java)

        val plan = target.provider { JdkPlan.of(jdk.release.orNull, jdk.testJdks.get()) }

        target.extensions.getByType<JavaPluginExtension>().toolchain.languageVersion
            .set(plan.map { JavaLanguageVersion.of(it.buildJdk) })
        target.tasks.withType<JavaCompile>().configureEach {
            options.release.set(plan.map { it.release })
            options.encoding = "UTF-8"
        }
        target.tasks.withType<Javadoc>().configureEach { options.encoding = "UTF-8" }
        target.tasks.withType<ProcessResources>().configureEach { filteringCharset = "UTF-8" }
        // Every test task, including the testOn<N> ones, runs JUnit Platform. Anything else a project sets on its
        // tests belongs in tasks.withType<Test> so that it applies to all of them.
        target.tasks.withType<Test>().configureEach {
            useJUnitPlatform()
            // Each test task gets its own temporary directory, so that tests do not see each other's files.
            systemProperty("java.io.tmpdir", temporaryDir.absolutePath)
        }

        configureFix(target)

        target.tasks.register("describe", Describe::class.java) {
            group = "help"
            description = "Prints what this project is: JDKs, features and the commands to use."
            type.convention("jcommon")
            projectName.set(target.name)
            facts.add(plan.map { "release: ${it.release}" })
            facts.add(plan.map { "build JDK: ${it.buildJdk}" })
            facts.add(plan.map { "testOn: ${it.testOn.joinToString()}" })
        }

        target.tasks.register("quick") {
            group = "verification"
            description = "Compiles and runs the tests on the build JDK only."
            dependsOn("test")
        }

        target.afterEvaluate {
            val toolchains = extensions.getByType<JavaToolchainService>()
            val testSources = extensions.getByType<SourceSetContainer>().named("test")
            plan.get().extraTestJdks.forEach { version ->
                val testOn = tasks.register<Test>("testOn$version") {
                    group = "verification"
                    description = "Runs the tests on JDK $version."
                    testClassesDirs = testSources.get().output.classesDirs
                    classpath = testSources.get().runtimeClasspath
                    javaLauncher.set(toolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(version)) })
                }
                tasks.named("check") { dependsOn(testOn) }
            }
        }
    }

    // Nothing here changes how lines are wrapped (no full formatter), and the Spotless setup is owned by this plugin.
    // It does not add a repository for google-java-format: with repositories declared in settings, a project
    // repository would be rejected.
    private fun configureFix(target: Project) {
        target.plugins.apply(SpotlessPlugin::class.java)
        target.extensions.configure(SpotlessExtension::class.java) {
            java {
                target("src/*/java/**/*.java") // source directories only: not resources, not generated sources
                lineEndings = LineEnding.UNIX
                removeUnusedImports()
                importOrder("", "javax|java", "\\#") // IntelliJ's default: others, then javax/java, then static
                trimTrailingWhitespace()
                endWithNewline()
            }
        }
        target.tasks.register("fix") {
            group = "verification"
            description = "Applies the deterministic fixes (imports, trailing whitespace, final newline)."
            dependsOn("spotlessApply")
        }
    }
}
