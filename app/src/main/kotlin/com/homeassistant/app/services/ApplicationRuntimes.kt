package com.homeassistant.app.services

import com.homeassistant.platform.runtime.Runtime
import com.homeassistant.platform.runtime.RuntimeState

/** Runs [runtimes] as long as the application: they start in order and stop in reverse order. */
internal class ApplicationRuntimes(private val runtimes: List<Runtime>) : AutoCloseable {
    /** Whether every managed runtime is running. */
    val isReady: Boolean
        get() = runtimes.all { it.state == RuntimeState.RUNNING }

    /** Starts the managed runtimes in order. */
    fun start() {
        runtimes.forEach(Runtime::start)
    }

    /** Stops every runtime even when one fails, then throws the first failure with the others suppressed. */
    override fun close() {
        val failures = runtimes.asReversed().mapNotNull { runCatching(it::stop).exceptionOrNull() }
        failures.firstOrNull()?.let { first ->
            failures.drop(1).forEach(first::addSuppressed)
            throw first
        }
    }
}
