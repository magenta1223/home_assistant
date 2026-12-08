package com.homeassistant.adapter.inbound.scheduler

import com.homeassistant.feature.sourceimport.api.port.inbound.AnalyzeSubmittedSources
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAnalysisResult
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
        ).runRound()
        assertEquals(1, runs)
    }

    @Test
    fun `a failing round is contained`() {
        SourceImportWorker(AnalyzeSubmittedSources { error("store unavailable") }).runRound()
    }
}
