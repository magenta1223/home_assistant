package com.homeassistant.platform.runtime

import org.slf4j.LoggerFactory
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Runs [execute] every [intervalSeconds] after the previous run ends, from start until stop. Every run is on the one
 * daemon thread named [threadName], so two runs of a worker never overlap. [runSoon] asks for a run in between.
 */
abstract class ScheduledWorker(
    private val threadName: String,
    private val intervalSeconds: Long,
) : AbstractRuntime() {
    private val log = LoggerFactory.getLogger(javaClass)
    private val executor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, threadName).apply { isDaemon = true }
    }

    /** One run of the worker's work. */
    protected abstract fun execute()

    /**
     * Has [execute] run without waiting for the interval, after the run in progress if there is one. Does nothing
     * unless the worker is running.
     */
    fun runSoon() {
        if (state == RuntimeState.RUNNING) executor.execute(::runRound)
    }

    final override fun onStart() {
        executor.scheduleWithFixedDelay(::runRound, 0, intervalSeconds, TimeUnit.SECONDS)
    }

    final override fun onStop() {
        executor.shutdownNow()
    }

    /** Contains every failure: an exception escaping a scheduled task would cancel later runs. */
    internal fun runRound() {
        runCatching(::execute).onFailure { log.warn("Scheduled run failed worker={}", threadName, it) }
    }
}
