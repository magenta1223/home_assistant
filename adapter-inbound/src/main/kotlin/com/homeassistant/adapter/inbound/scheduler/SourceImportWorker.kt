package com.homeassistant.adapter.inbound.scheduler

import com.homeassistant.application.port.inbound.sourceimport.AnalyzeSubmittedSources
import com.homeassistant.application.port.inbound.sourceimport.SourceAnalysisResult
import com.homeassistant.infrastructure.runtime.AbstractRuntime
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Runs [AnalyzeSubmittedSources] every [intervalSeconds] and logs how each analyzed job ended. Every run is on the one
 * thread of [executor], so two analyses never call the language model at the same time.
 */
class SourceImportWorker(
    private val analyzeSubmittedSources: AnalyzeSubmittedSources,
    private val intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "source-import-jobs").apply { isDaemon = true }
    },
) : AbstractRuntime() {
    override fun onStart() {
        executor.scheduleWithFixedDelay(::analyzeReadyJobs, 0, intervalSeconds, TimeUnit.SECONDS)
    }

    /** Contains every failure: an exception escaping a scheduled task would cancel later runs. */
    internal fun analyzeReadyJobs() {
        runCatching { runBlocking { analyzeSubmittedSources.analyzeReadyJobs() } }
            .onSuccess { analyzed -> analyzed.forEach(::log) }
            .onFailure { log.warn("Source import round failed", it) }
    }

    override fun onStop() {
        executor.shutdownNow()
    }

    private fun log(analysis: SourceAnalysisResult) {
        when (analysis) {
            is SourceAnalysisResult.Completed ->
                log.info("Source import job completed jobId={} records={}", analysis.jobId, analysis.recordCount)
            is SourceAnalysisResult.Failed ->
                log.warn("Source import job failed jobId={} reason={}", analysis.jobId, analysis.reason)
        }
    }

    private companion object {
        const val DEFAULT_INTERVAL_SECONDS = 10L
        val log = LoggerFactory.getLogger(SourceImportWorker::class.java)
    }
}
