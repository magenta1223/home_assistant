package com.homeassistant.feature.sourceimport.port.outbound

import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * A source import [requestedBy] asked for in [household]: the newly stored [sourceRecordIds] of [source] and the stored
 * reference to interpret, whose records are readable as [access].
 */
data class SourceImportSubmission(
    val requestedBy: UserId,
    val household: HouseholdId,
    val source: SourceDescriptor,
    val sourceRecordIds: List<Int>,
    val referenceId: Int?,
    val access: AccessControl,
)

/** A stored [submission] and how far its import has come. */
data class SourceImportJob(
    val id: Int,
    val submission: SourceImportSubmission,
    val status: SourceImportJobStatus,
    /** Monotonically increasing claim generation used to fence stale workers. */
    val attempt: Int,
    /** How many source records the completed import covers; null until the job completes. */
    val recordCount: Int?,
    /** Why the latest attempt failed; null when no attempt failed or the job completed. */
    val lastError: String?,
)

/** Durable queue of submitted source imports. Every condition is applied by the storage, so no caller filters what it has already read. */
interface SourceImportJobQueue {
    /** Stores [submission] as a pending job and returns it. */
    fun enqueue(submission: SourceImportSubmission, now: Long): SourceImportJob

    /**
     * Claims the oldest job that may be claimed in [window] and increments its attempt count, or returns null when none
     * may be.
     */
    fun claimNext(now: Long, window: ClaimWindow): SourceImportJob?

    /** Records the [recordCount] of the import; returns true only when the matching in-progress generation was transitioned. */
    fun markCompleted(jobId: Int, expectedAttempt: Int, recordCount: Int, now: Long): Boolean

    /** Returns true only when the matching in-progress generation was transitioned. */
    fun markFailed(jobId: Int, expectedAttempt: Int, error: String, now: Long): Boolean

    /** Up to [limit] jobs [requester] submitted, the latest submitted first. */
    fun findRecentRequestedBy(requester: UserId, limit: Int): List<RecentImportJob>

    /** How many of the jobs any of [requesters] submitted are in each status; a status with none is left out. */
    fun findStatusCountsRequestedBy(requesters: Set<UserId>): Map<SourceImportJobStatus, Int>

    /** Up to [limit] failed jobs any of [requesters] submitted, the latest failure first. */
    fun findRecentFailedRequestedBy(requesters: Set<UserId>, limit: Int): List<FailedImportJob>
}

/** The job [id] importing [sourceName] and how far it had come when it last changed at [updatedAt]. */
data class RecentImportJob(
    val id: Int,
    val sourceName: String,
    val status: SourceImportJobStatus,
    val recordCount: Int?,
    val lastError: String?,
    val updatedAt: Long,
)

/** A job importing [sourceName] whose latest of [attempts] attempts failed with [lastError] at [failedAt]. */
data class FailedImportJob(
    val sourceName: String,
    val attempts: Int,
    val lastError: String?,
    val failedAt: Long,
)
