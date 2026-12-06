package dev.siroshun.gradle.plugins.jcommon

import javax.inject.Inject
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Classpath
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.api.tasks.testing.Test

/** The `tests { }` block. Call `junit` once per project: every call adds its own BOM and dependencies. */
abstract class TestsExtension @Inject constructor(private val project: Project) {

    private val dependencies: DependencyHandler = project.dependencies

    /** Runs the tests with JUnit Jupiter; [bom] is JUnit's BOM, which decides the versions of everything JUnit. */
    fun junit(bom: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("testImplementation", dependencies.platform(bom))
        addJupiter()
    }

    /**
     * Tests with `mockito-core`, which is also the `-javaagent` of the test JVM (Mockito attaches itself otherwise, which
     * newer JDKs warn about and will refuse). The agent is the jar of the test runtime classpath, so it is the version the
     * tests use. Needs Mockito 5.14 or later: older jars have no `Premain-Class` (checked for 5.13.0 and 5.14.0).
     */
    fun mockito(mockito: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("testImplementation", mockito)
        val agent = project.configurations.named("testRuntimeClasspath").map { classpath ->
            classpath.incoming.artifactView {
                componentFilter { id -> id is ModuleComponentIdentifier && id.group == "org.mockito" && id.module == "mockito-core" }
            }.files
        }
        project.tasks.withType(Test::class.java).configureEach { jvmArgumentProviders.add(JavaAgent(project.files(agent))) }
    }

    private fun addJupiter() {
        dependencies.add("testImplementation", "org.junit.jupiter:junit-jupiter")
        // Gradle 9 does not provide the launcher any more; it has to be on the runtime classpath.
        dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
    }
}

/** `-javaagent:<the jar>`, with the jar as an input of the test task. */
private class JavaAgent(@get:Classpath val jar: FileCollection) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> {
        if (jar.isEmpty) {
            throw GradleException(
                "Invalid tests settings\n  mockito-core is not on the test runtime classpath.\n" +
                    "  Possible solution: give tests { mockito(...) } the catalog entry of org.mockito:mockito-core."
            )
        }
        return listOf("-javaagent:${jar.singleFile.absolutePath}")
    }
}
