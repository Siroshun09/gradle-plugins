package dev.siroshun.gradle.plugins.settings

import java.util.concurrent.atomic.AtomicLong
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.tooling.events.FinishEvent
import org.gradle.tooling.events.OperationCompletionListener

/**
 * Remembers when the first task of this build started. A new instance is created for every build,
 * also when the configuration cache is reused, so it cannot go stale the way a value captured at
 * configuration time does. A report older than this was not written by this build.
 */
abstract class BuildClock : BuildService<BuildServiceParameters.None>, OperationCompletionListener {
    private val first = AtomicLong(Long.MAX_VALUE)

    /** Start of the earliest task that finished in this build, or [Long.MAX_VALUE] if none did. */
    val startMillis: Long get() = first.get()

    override fun onFinish(event: FinishEvent) {
        first.accumulateAndGet(event.result.startTime, ::minOf)
    }
}
