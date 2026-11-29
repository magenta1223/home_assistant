package com.homeassistant.application.port.inbound.sourceimport

/** Completes submitted source analyses one job at a time, so every record they cover is stored for memory updates. */
fun interface AnalyzeSubmittedSources {
    /**
     * Analyzes the ready jobs one at a time, oldest first, until none is ready: claims each, stores the records
     * interpreted from its reference, and records on the job how many source records it covers. Returns how each
     * analyzed job ended, in order; empty when no job was ready.
     */
    suspend fun analyzeReadyJobs(): List<SourceAnalysisResult>
}

/** How the analysis of one job ended. */
sealed interface SourceAnalysisResult {
    /** Job [jobId] covers [recordCount] stored source records: its submitted records and its interpreted reference. */
    data class Completed(val jobId: Int, val recordCount: Int) : SourceAnalysisResult

    /** Job [jobId] failed for [reason] and waits for a retry until its attempt limit is reached. */
    data class Failed(val jobId: Int, val reason: String) : SourceAnalysisResult
}
