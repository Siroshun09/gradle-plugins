package dev.siroshun.gradle.plugins.jcommon

import javax.inject.Inject
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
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
     * Tests with Mockito, loaded as a Java agent: Mockito's inline mocking attaches itself to the running JVM otherwise,
     * which newer JDKs warn about and will refuse.
     */
    fun mockito(mockito: Provider<MinimalExternalModuleDependency>) {
        dependencies.add("testImplementation", mockito)
        val agent = project.configurations.create("mockitoAgent") {
            isCanBeConsumed = false
            isTransitive = false
        }
        dependencies.addProvider("mockitoAgent", mockito)
        project.tasks.withType(Test::class.java).configureEach { jvmArgumentProviders.add(JavaAgent(agent)) }
    }

    private fun addJupiter() {
        dependencies.add("testImplementation", "org.junit.jupiter:junit-jupiter")
        // Gradle 9 does not provide the launcher any more; it has to be on the runtime classpath.
        dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
    }
}

/** `-javaagent:<the jar>`, with the jar as an input of the test task. */
private class JavaAgent(@get:Classpath val jar: FileCollection) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-javaagent:${jar.singleFile.absolutePath}")
}
