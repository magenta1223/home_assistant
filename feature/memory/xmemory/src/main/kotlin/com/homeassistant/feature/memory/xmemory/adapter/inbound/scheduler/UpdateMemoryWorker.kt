package com.homeassistant.feature.memory.xmemory.adapter.inbound.scheduler

import com.homeassistant.feature.memory.api.port.inbound.MemoryUpdateResult
import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationOutcome
import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationResult
import com.homeassistant.feature.memory.api.port.inbound.UpdateMemory
import com.homeassistant.platform.runtime.ScheduledWorker
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

/**
 * Runs [com.homeassistant.feature.memory.api.port.inbound.UpdateMemory] every [intervalSeconds] and logs what each round changed.
 */
class UpdateMemoryWorker(
    private val updateMemory: UpdateMemory,
    private val batchSize: Int = DEFAULT_BATCH_SIZE,
    intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
) : ScheduledWorker("memory-update", intervalSeconds) {
    override fun execute() {
        log(runBlocking { updateMemory.execute(batchSize) })
    }

    private fun log(update: MemoryUpdateResult) {
        when (update) {
            MemoryUpdateResult.Skipped -> log.debug("Memory update skipped: the memory services are not ready")
            is MemoryUpdateResult.Completed -> if (update.sources.isNotEmpty()) {
                log.info("Memory updated sources={} sourceFailures={}", update.sources.size, failures(update.sources))
            }
            is MemoryUpdateResult.Stopped -> log.warn(
                "Memory update stopped sources={} sourceFailures={} reason={}",
                update.sources.size, failures(update.sources), update.reason,
            )
        }
    }

    private fun failures(sources: List<SourceMemorizationResult>): Int =
        sources.count { it.outcome is SourceMemorizationOutcome.Failed }

    private companion object {
        const val DEFAULT_BATCH_SIZE = 20
        const val DEFAULT_INTERVAL_SECONDS = 60L
        val log = LoggerFactory.getLogger(UpdateMemoryWorker::class.java)
    }
}