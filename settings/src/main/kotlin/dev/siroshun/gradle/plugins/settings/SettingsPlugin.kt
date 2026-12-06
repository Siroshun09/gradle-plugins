package dev.siroshun.gradle.plugins.settings

import java.nio.file.Files
import java.nio.file.Path
import javax.inject.Inject
import org.gradle.api.Plugin
import org.gradle.api.flow.BuildWorkResult
import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import org.gradle.api.initialization.Settings
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input

/**
 * Prints one summary at the end of the build (and writes `build/reports/summary/summary.json`),
 * so that a successful build is a single line and a failed one shows the failing assertions.
 */
abstract class SettingsPlugin : Plugin<Settings> {

    @get:Inject
    protected abstract val flowScope: FlowScope

    @get:Inject
    protected abstract val flowProviders: FlowProviders

    override fun apply(settings: Settings) {
        val startMillis = System.currentTimeMillis()
        val rootDir = settings.settingsDir.absolutePath
        flowScope.always(SummaryAction::class.java) {
            parameters.result.set(flowProviders.buildWorkResult)
            parameters.rootDir.set(rootDir)
            parameters.startMillis.set(startMillis)
        }
    }

    interface Parameters : FlowParameters {
        @get:Input
        val result: Property<BuildWorkResult>

        @get:Input
        val rootDir: Property<String>

        @get:Input
        val startMillis: Property<Long>
    }

    abstract class SummaryAction : FlowAction<Parameters> {
        override fun execute(parameters: Parameters) {
            val root = Path.of(parameters.rootDir.get())
            val summary = TestSummary.fromXml(reportsWrittenSince(root, parameters.startMillis.get()))
            val failure = parameters.result.get().failure.map { it.message.orEmpty().lineSequence().firstOrNull().orEmpty() }
                .orElse(null)
            SummaryFormat.lines(summary, failure).forEach(::println)
            val out = root.resolve("build/reports/summary/summary.json")
            Files.createDirectories(out.parent)
            Files.writeString(out, SummaryFormat.json(summary, failure))
        }

        // Only reports written by this build: stale reports from an earlier run must not be counted.
        private fun reportsWrittenSince(root: Path, startMillis: Long): List<Path> =
            Files.walk(root).use { paths ->
                paths.filter {
                    val s = it.toString()
                    s.endsWith(".xml") && s.contains("/build/test-results/") && !s.contains("/binary/") &&
                        Files.getLastModifiedTime(it).toMillis() >= startMillis
                }.toList()
            }
    }
}
