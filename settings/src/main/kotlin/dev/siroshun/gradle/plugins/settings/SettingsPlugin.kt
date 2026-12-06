package dev.siroshun.gradle.plugins.settings

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import org.gradle.api.Plugin
import org.gradle.api.flow.BuildWorkResult
import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import org.gradle.api.initialization.Settings
import org.gradle.api.provider.Property
import org.gradle.api.services.ServiceReference
import org.gradle.api.tasks.Input
import org.gradle.build.event.BuildEventsListenerRegistry

/**
 * Prints one summary at the end of the build (and writes `build/reports/summary/summary.json`),
 * so that a successful build is a single line and a failed one shows the failing assertions.
 */
abstract class SettingsPlugin : Plugin<Settings> {

    @get:Inject
    protected abstract val flowScope: FlowScope

    @get:Inject
    protected abstract val flowProviders: FlowProviders

    @get:Inject
    protected abstract val listenerRegistry: BuildEventsListenerRegistry

    override fun apply(settings: Settings) {
        // Learns when this build's tasks started, so that reports from earlier builds can be told apart.
        val clock = settings.gradle.sharedServices.registerIfAbsent("buildClock", BuildClock::class.java) {}
        listenerRegistry.onTaskCompletion(clock)
        val rootDir = settings.settingsDir.absolutePath
        flowScope.always(SummaryAction::class.java) {
            parameters.result.set(flowProviders.buildWorkResult)
            parameters.rootDir.set(rootDir)
            parameters.clock.set(clock)
        }
    }

    interface Parameters : FlowParameters {
        @get:Input
        val result: Property<BuildWorkResult>

        @get:Input
        val rootDir: Property<String>

        @get:ServiceReference("buildClock")
        val clock: Property<BuildClock>
    }

    abstract class SummaryAction : FlowAction<Parameters> {
        override fun execute(parameters: Parameters) {
            // The summary is a convenience: it must never be the reason a build fails.
            try {
                val root = Path.of(parameters.rootDir.get())
                val summary = TestSummary.fromXml(reportsWrittenSince(root, parameters.clock.get().startMillis - MTIME_TOLERANCE_MILLIS))
                val failure = parameters.result.get().failure
                    .map { it.message.orEmpty().lineSequence().firstOrNull().orEmpty() }.orElse(null)
                SummaryFormat.lines(summary, failure).forEach(::println)
                if (summary.total > 0 || failure != null) {
                    val out = root.resolve("build/reports/summary/summary.json")
                    Files.createDirectories(out.parent)
                    Files.writeString(out, SummaryFormat.json(summary, failure))
                }
            } catch (e: Exception) {
                System.err.println("Could not write the build summary: $e")
            }
        }

        // Only reports written by this build: stale reports from an earlier run must not be counted.
        private fun reportsWrittenSince(root: Path, startMillis: Long): List<Path> {
            val reports = mutableListOf<Path>()
            Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult =
                    if (dir.fileName?.toString() in SKIPPED_DIRECTORIES) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (file.toString().endsWith(".xml") && isTestResult(file) && attrs.lastModifiedTime().toMillis() >= startMillis) {
                        reports.add(file)
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
            })
            return reports
        }

        // build/test-results/<task>/TEST-*.xml (not the binary results)
        private fun isTestResult(file: Path): Boolean {
            val names = file.map { it.toString() }
            val i = names.indexOf("test-results")
            return i > 0 && names[i - 1] == "build" && "binary" !in names
        }
    }

    private companion object {
        // File modification times come from a coarse kernel clock and can be a few milliseconds behind
        // System.currentTimeMillis(), so a report written right after the first task started may look older.
        const val MTIME_TOLERANCE_MILLIS = 100L
        val SKIPPED_DIRECTORIES = setOf(".git", ".gradle", "node_modules")
    }
}
