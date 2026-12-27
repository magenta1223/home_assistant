package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus.COMPLETED
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus.FAILED
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus.PENDING
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus.PROCESSING
import com.homeassistant.feature.sourceimport.port.outbound.FailedImportJob
import com.homeassistant.feature.sourceimport.port.outbound.RecentImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.platform.persistence.claimable
import com.homeassistant.platform.persistence.failureReason
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.v1.core.*
import org.jetbrains.exposed.v1.jdbc.*

/** Keeps the queue of submitted import jobs in [db]. */
class SourceImportJobQueueRepository(private val db: SqliteDatabases) : SourceImportJobQueue {
    override fun enqueue(submission: SourceImportSubmission, now: Long): SourceImportJob = db.write {
        val jobId = SourceImportJobTable.insert {
            it[requestedByUserId] = submission.requestedBy.value
            it[householdId] = submission.household.value
            it[sourceType] = submission.source.type
            it[sourceName] = submission.source.name
            it[referenceId] = submission.referenceId
            it[visibility] = submission.access.visibility.name
            it[status] = PENDING.name
            it[attempts] = 0
            it[recordCount] = null
            it[lastError] = null
            it[updatedAt] = now
        }[SourceImportJobTable.id]
        SourceImportJobRecordTable.batchInsert(submission.sourceRecordIds.distinct()) { sourceRecordId ->
            this[SourceImportJobRecordTable.jobId] = jobId
            this[SourceImportJobRecordTable.sourceRecordId] = sourceRecordId
        }
        SourceImportJobViewerTable.batchInsert(submission.access.allowedUserIds) { allowedUserId ->
            this[SourceImportJobViewerTable.jobId] = jobId
            this[SourceImportJobViewerTable.userId] = allowedUserId
        }
        findJob(jobId)!!
    }

    override fun claimNext(now: Long, window: ClaimWindow): SourceImportJob? = db.write {
        val ready = claimable(SourceImportJobTable.status, SourceImportJobTable.updatedAt, SourceImportJobTable.attempts, window)
        val row = SourceImportJobTable.selectAll()
            .where { ready }
            .orderBy(SourceImportJobTable.id)
            .limit(1)
            .singleOrNull() ?: return@write null
        val jobId = row[SourceImportJobTable.id]
        val claimed = SourceImportJobTable.update({ (SourceImportJobTable.id eq jobId) and ready }) {
            it[status] = PROCESSING.name
            it[attempts] = row[SourceImportJobTable.attempts] + 1
            it[updatedAt] = now
        }
        if (claimed == 0) null else findJob(jobId)
    }

    override fun markCompleted(jobId: Int, expectedAttempt: Int, recordCount: Int, now: Long): Boolean =
        transition(jobId, expectedAttempt, COMPLETED, recordCount, null, now)

    override fun markFailed(jobId: Int, expectedAttempt: Int, error: String, now: Long): Boolean =
        transition(jobId, expectedAttempt, FAILED, null, failureReason(error), now)

    override fun findRecentRequestedBy(requester: UserId, limit: Int): List<RecentImportJob> = db.read {
        SourceImportJobTable.select(
            SourceImportJobTable.id,
            SourceImportJobTable.sourceName,
            SourceImportJobTable.status,
            SourceImportJobTable.recordCount,
            SourceImportJobTable.lastError,
            SourceImportJobTable.updatedAt,
        )
            .where { SourceImportJobTable.requestedByUserId eq requester.value }
            .orderBy(SourceImportJobTable.id, SortOrder.DESC)
            .limit(limit)
            .map {
                RecentImportJob(
                    id = it[SourceImportJobTable.id],
                    sourceName = it[SourceImportJobTable.sourceName],
                    status = SourceImportJobStatus.valueOf(it[SourceImportJobTable.status]),
                    recordCount = it[SourceImportJobTable.recordCount],
                    lastError = it[SourceImportJobTable.lastError],
                    updatedAt = it[SourceImportJobTable.updatedAt],
                )
            }
    }

    override fun findStatusCountsRequestedBy(requesters: Set<UserId>): Map<SourceImportJobStatus, Int> = db.read {
        val jobs = SourceImportJobTable.id.count()
        SourceImportJobTable.select(SourceImportJobTable.status, jobs)
            .where { SourceImportJobTable.requestedByUserId inList requesters.map(UserId::value) }
            .groupBy(SourceImportJobTable.status)
            .associate { SourceImportJobStatus.valueOf(it[SourceImportJobTable.status]) to it[jobs].toInt() }
    }

    override fun findRecentFailedRequestedBy(requesters: Set<UserId>, limit: Int): List<FailedImportJob> = db.read {
        SourceImportJobTable.select(
            SourceImportJobTable.sourceName,
            SourceImportJobTable.attempts,
            SourceImportJobTable.lastError,
            SourceImportJobTable.updatedAt,
        )
            .where {
                (SourceImportJobTable.requestedByUserId inList requesters.map(UserId::value)) and
                    (SourceImportJobTable.status eq FAILED.name)
            }
            .orderBy(SourceImportJobTable.updatedAt, SortOrder.DESC)
            .limit(limit)
            .map {
                FailedImportJob(
                    sourceName = it[SourceImportJobTable.sourceName],
                    attempts = it[SourceImportJobTable.attempts],
                    lastError = it[SourceImportJobTable.lastError],
                    failedAt = it[SourceImportJobTable.updatedAt],
                )
            }
    }

    private fun transition(
        jobId: Int,
        expectedAttempt: Int,
        next: SourceImportJobStatus,
        recordCount: Int?,
        error: String?,
        now: Long,
    ): Boolean = db.write {
        SourceImportJobTable.update({
            (SourceImportJobTable.id eq jobId) and
                (SourceImportJobTable.status eq PROCESSING.name) and
                (SourceImportJobTable.attempts eq expectedAttempt)
        }) {
            it[status] = next.name
            it[SourceImportJobTable.recordCount] = recordCount
            it[lastError] = error
            it[updatedAt] = now
        } == 1
    }

    /** The job [jobId] with its source records, oldest first, read inside the caller's transaction. */
    private fun findJob(jobId: Int): SourceImportJob? =
        SourceImportJobTable.selectAll().where { SourceImportJobTable.id eq jobId }.singleOrNull()?.let { row ->
            val sourceRecordIds = SourceImportJobRecordTable.select(SourceImportJobRecordTable.sourceRecordId)
                .where { SourceImportJobRecordTable.jobId eq jobId }
                .orderBy(SourceImportJobRecordTable.sourceRecordId)
                .map { it[SourceImportJobRecordTable.sourceRecordId] }
            SourceImportJob(
                id = jobId,
                submission = SourceImportSubmission(
                    requestedBy = UserId(row[SourceImportJobTable.requestedByUserId]),
                    household = HouseholdId(row[SourceImportJobTable.householdId]),
                    source = SourceDescriptor(row[SourceImportJobTable.sourceType], row[SourceImportJobTable.sourceName]),
                    sourceRecordIds = sourceRecordIds,
                    referenceId = row[SourceImportJobTable.referenceId],
                    access = row.toAccess(),
                ),
                status = SourceImportJobStatus.valueOf(row[SourceImportJobTable.status]),
                attempt = row[SourceImportJobTable.attempts],
                recordCount = row[SourceImportJobTable.recordCount],
                lastError = row[SourceImportJobTable.lastError],
            )
        }

    /** The audience the job's records are stored for, read inside the caller's transaction. */
    private fun ResultRow.toAccess(): AccessControl {
        val visibility = Visibility.valueOf(this[SourceImportJobTable.visibility])
        val viewers = SourceImportJobViewerTable.select(SourceImportJobViewerTable.userId)
            .where { SourceImportJobViewerTable.jobId eq this@toAccess[SourceImportJobTable.id] }
            .mapTo(linkedSetOf()) { it[SourceImportJobViewerTable.userId] }
        return AccessControl(visibility, viewers)
    }
}
