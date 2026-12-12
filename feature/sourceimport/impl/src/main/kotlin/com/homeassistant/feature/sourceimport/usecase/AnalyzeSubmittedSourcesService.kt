package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.api.port.inbound.AnalyzeSubmittedSources
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAnalysisResult
import com.homeassistant.feature.sourceimport.domain.SourceRecord
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpretation
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpretationResult
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpreter
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

/**
 * Claims submitted analyses from the [SourceImportJobQueue] one at a time until none is ready, stores the records
 * interpreted from their reference, publishes [SourceRecordsStored] for every record the job covers to the [listeners],
 * and records each outcome on the job. A listener that fails fails the job, so the event is published again on retry.
 * A failed job is retried after [retryDelayMillis] until [maxAttempts]; a job left in progress longer than
 * [processingLeaseMillis] is reclaimed.
 */
class AnalyzeSubmittedSourcesService(
    private val jobs: SourceImportJobQueue,
    private val sourceRecords: SourceRecordRepository,
    private val referenceInterpreter: SourceReferenceInterpreter,
    private val listeners: List<SourceRecordsStoredListener>,
    private val clock: Clock = Clock.systemUTC(),
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val processingLeaseMillis: Long = DEFAULT_PROCESSING_LEASE_MILLIS,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
) : AnalyzeSubmittedSources {
    init {
        require(retryDelayMillis >= 0) { "retryDelayMillis must not be negative" }
        require(processingLeaseMillis > 0) { "processingLeaseMillis must be positive" }
        require(maxAttempts > 0) { "maxAttempts must be positive" }
    }

    override suspend fun analyzeReadyJobs(): List<SourceAnalysisResult> = buildList {
        for (job in generateSequence(::claimNext)) add(analyze(job))
    }

    /** Stores the records [job] covers, announces them, and records on the job how that ended. */
    private suspend fun analyze(job: SourceImportJob): SourceAnalysisResult =
        runCatching { storeRecords(job.submission).also(::publishStored).size }
            .fold(
                onSuccess = { recordCount ->
                    jobs.markCompleted(job.id, job.attempt, recordCount, clock.millis())
                    SourceAnalysisResult.Completed(job.id, recordCount)
                },
                onFailure = { failure ->
                    if (failure is CancellationException) throw failure
                    val reason = failure.message ?: failure.javaClass.simpleName
                    jobs.markFailed(job.id, job.attempt, reason, clock.millis())
                    SourceAnalysisResult.Failed(job.id, reason)
                },
            )

    /** The oldest job that is ready now. */
    private fun claimNext(): SourceImportJob? {
        val now = clock.millis()
        return jobs.claimNext(
            now = now,
            retryBefore = now - retryDelayMillis,
            staleProcessingBefore = now - processingLeaseMillis,
            maxAttempts = maxAttempts,
        )
    }

    /**
     * Stores the records of [submission]'s interpreted reference and returns the ids of every source record it covers:
     * its newly submitted records and every record of its reference.
     */
    private suspend fun storeRecords(submission: SourceImportSubmission): List<Int> =
        (submission.sourceRecordIds + referenceRecords(submission).map { it.id }).distinct()

    /** Tells every listener that the records [recordIds] were stored. */
    private fun publishStored(recordIds: List<Int>) {
        val event = SourceRecordsStored(sourceRecords.findByIds(recordIds))
        listeners.forEach { it.onStored(event) }
    }

    /** The records of [submission]'s interpreted reference, stored now or by an earlier attempt; empty when it has none. */
    private suspend fun referenceRecords(submission: SourceImportSubmission): List<SourceRecord> {
        val referenceId = submission.referenceId ?: return emptyList()
        val reference = checkNotNull(sourceRecords.findReferenceContent(referenceId)) { "reference $referenceId is not stored" }
        val drafts = interpretSegments(reference).map { it.toRecordOf(reference) }
        return when (val saved = sourceRecords.save(submission.source, drafts, submission.requestedBy, submission.household, submission.access)) {
            is SourceRecordSaveResult.Saved -> saved.newRecords + saved.alreadyStoredRecords
            is SourceRecordSaveResult.AccessConflict ->
                error("reference records already exist with a different audience: ${submission.source.name}")
        }
    }

    /** The segments of [reference]; fails on a rejected file and an empty result. */
    private suspend fun interpretSegments(reference: SourceReferenceDraft): List<SourceReferenceInterpretation> {
        val segments = when (val result = referenceInterpreter.interpret(reference)) {
            is SourceReferenceInterpretationResult.Interpreted -> result.segments
            is SourceReferenceInterpretationResult.Rejected -> error(result.reason)
        }
        check(segments.isNotEmpty()) { "reference did not contain interpretable content" }
        return segments
    }

    /** This segment as a record of [reference], keyed by the file hash and segment so a re-upload is deduplicated. */
    private fun SourceReferenceInterpretation.toRecordOf(reference: SourceReferenceDraft): SourceRecordDraft =
        SourceRecordDraft(
            deduplicationKey = "reference:${reference.sha256}:$segmentKey",
            content = buildString {
                appendLine("[reference: ${reference.fileName}, $segmentKey]")
                append(content.trim())
            },
            reference = reference,
        )

    companion object {
        const val DEFAULT_RETRY_DELAY_MILLIS = 60_000L
        const val DEFAULT_PROCESSING_LEASE_MILLIS = 10 * 60_000L
        const val DEFAULT_MAX_ATTEMPTS = 5
    }
}
