package com.homeassistant.feature.sourceimport.adapter.inbound.scheduler

import com.homeassistant.feature.sourceimport.adapter.inbound.SourceImportWorker
import com.homeassistant.feature.sourceimport.api.port.inbound.AnalyzeSubmittedSources
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAnalysisResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

class SourceImportWorkerTest {
    @Test
    fun `a started worker analyzes the ready jobs`() {
        val analyzed = CountDownLatch(1)
        val worker = SourceImportWorker(
            AnalyzeSubmittedSources {
                analyzed.countDown()
                listOf(
                    SourceAnalysisResult.Completed(jobId = 1, recordCount = 2),
                    SourceAnalysisResult.Failed(jobId = 2, reason = "extractor unavailable")
                )
            },
        )

        worker.start()
        try {
            assertTrue(analyzed.await(5, TimeUnit.SECONDS))
        } finally {
            worker.stop()
        }
    }
}
