package dev.siroshun.gradle.plugins.jcommon

import org.gradle.api.DefaultTask
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Prints what this project is, as Markdown, so that an AGENTS.md can say "run `./gradlew describe`" instead of
 * repeating facts that go stale. Plugins add their own lines to [facts].
 */
@DisableCachingByDefault(because = "Prints to the console")
abstract class Describe : DefaultTask() {

    @get:Input
    abstract val type: Property<String>

    /** `Name: value` lines of the Java and publication settings. */
    @get:Input
    abstract val facts: ListProperty<String>

    @get:Input
    abstract val projectName: Property<String>

    @TaskAction
    fun describe() {
        val text = buildString {
            appendLine("# ${projectName.get()} (${type.get()})")
            appendLine()
            facts.get().forEach { appendLine("- $it") }
            appendLine()
            appendLine("Commands:")
            appendLine("- `./gradlew fix`: applies imports, trailing whitespace and final newline fixes")
            appendLine("- `./gradlew quick`: compiles and runs the tests on the build JDK")
            appendLine("- `./gradlew check`: everything, including the tests on every `testOn` JDK")
        }
        logger.quiet(text.trimEnd())
    }
}
