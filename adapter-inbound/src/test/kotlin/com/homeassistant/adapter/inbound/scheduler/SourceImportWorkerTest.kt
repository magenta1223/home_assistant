package com.homeassistant.adapter.inbound.scheduler

import com.homeassistant.application.port.inbound.sourceimport.AnalyzeSubmittedSources
import com.homeassistant.application.port.inbound.sourceimport.SourceAnalysisResult
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceImportWorkerTest {
    @Test
    fun `a run analyzes the ready jobs once`() {
        var runs = 0
        SourceImportWorker(
            AnalyzeSubmittedSources {
                runs++
                listOf(SourceAnalysisResult.Completed(jobId = 1, recordCount = 2), SourceAnalysisResult.Failed(jobId = 2, reason = "extractor unavailable"))
            },
        ).analyzeReadyJobs()
        assertEquals(1, runs)
    }

    @Test
    fun `a failing round is contained`() {
        SourceImportWorker(AnalyzeSubmittedSources { error("store unavailable") }).analyzeReadyJobs()
    }
}
