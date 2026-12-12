package com.homeassistant.feature.sourceimport.adapter.inbound.scheduler

import com.homeassistant.feature.sourceimport.api.port.inbound.AnalyzeSubmittedSources
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAnalysisResult
import com.homeassistant.platform.runtime.ScheduledWorker
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

/**
 * Runs [AnalyzeSubmittedSources] every [intervalSeconds] and logs how each analyzed job ended. Runs never overlap, so
 * two analyses never call the language model at the same time.
 */
class SourceImportWorker(
    private val analyzeSubmittedSources: AnalyzeSubmittedSources,
    intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
) : ScheduledWorker("source-import-jobs", intervalSeconds) {
    override fun execute() {
        runBlocking { analyzeSubmittedSources.analyzeReadyJobs() }.forEach(::log)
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
