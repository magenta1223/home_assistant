package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.SourceRecordExtractionTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.SourceRecordExtractionTable.EXTRACTED
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.SourceRecordExtractionTable.FAILED
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.SourceRecordExtractionTable.PENDING
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.SourceRecordExtractionTable.PROCESSING
import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import java.util.UUID

internal class EpisodeExtractionQueueRepository(private val db: SqliteDatabases) : EpisodeExtractionQueue {
    override fun addNew(records: List<StoredSourceRecord>, now: Long) {
        db.write {
            SourceRecordExtractionTable.batchInsert(records, ignore = true) { record ->
                this[SourceRecordExtractionTable.sourceRecordId] = record.id
                this[SourceRecordExtractionTable.status] = PENDING
                this[SourceRecordExtractionTable.attempts] = 0
                this[SourceRecordExtractionTable.claimId] = null
                this[SourceRecordExtractionTable.lastError] = null
                this[SourceRecordExtractionTable.updatedAt] = now
                this[SourceRecordExtractionTable.sourceType] = record.source.type
                this[SourceRecordExtractionTable.sourceName] = record.source.name
                this[SourceRecordExtractionTable.submittedBy] = record.submittedBy.value
                this[SourceRecordExtractionTable.recordedAt] = record.recordedAt
            }
        }
    }

    override fun claimNext(
        now: Long,
        retryBefore: Long,
        staleProcessingBefore: Long,
        maxAttempts: Int,
    ): EpisodeExtractionClaim? = db.write {
        require(maxAttempts > 0)
        val ready = readyCondition(retryBefore, staleProcessingBefore, maxAttempts)
        val first = readyRecords(ready).limit(1).singleOrNull() ?: return@write null
        val recordIds = readyRecords(ready and sameSourceAndSubmitter(first)).map { it[SourceRecordExtractionTable.sourceRecordId] }
        val claimId = UUID.randomUUID().toString()
        claim(recordIds, claimId, now)
        EpisodeExtractionClaim(
            claimId = claimId,
            submittedBy = UserId(first[SourceRecordExtractionTable.submittedBy]),
            source = MemorySourceDescriptor(first[SourceRecordExtractionTable.sourceType], first[SourceRecordExtractionTable.sourceName]),
            recordIds = recordIds,
        )
    }

    override fun markFailed(claimId: String, error: String, now: Long): Boolean = db.write {
        SourceRecordExtractionTable.update({
            (SourceRecordExtractionTable.claimId eq claimId) and (SourceRecordExtractionTable.status eq PROCESSING)
        }) {
            it[status] = FAILED
            it[lastError] = error.take(MAX_ERROR_LENGTH)
            it[updatedAt] = now
        } > 0
    }

    /** The queued records matching [condition], the earliest recorded first. */
    private fun readyRecords(condition: Op<Boolean>): Query =
        SourceRecordExtractionTable.selectAll()
            .where { condition }
            .orderBy(
                SourceRecordExtractionTable.recordedAt to SortOrder.ASC,
                SourceRecordExtractionTable.sourceRecordId to SortOrder.ASC,
            )

    /** The records of [row]'s source that [row]'s submitter submitted. */
    private fun sameSourceAndSubmitter(row: ResultRow): Op<Boolean> = SqlExpressionBuilder.run {
        (SourceRecordExtractionTable.sourceType eq row[SourceRecordExtractionTable.sourceType]) and
            (SourceRecordExtractionTable.sourceName eq row[SourceRecordExtractionTable.sourceName]) and
            (SourceRecordExtractionTable.submittedBy eq row[SourceRecordExtractionTable.submittedBy])
    }

    private fun readyCondition(retryBefore: Long, staleProcessingBefore: Long, maxAttempts: Int): Op<Boolean> =
        SqlExpressionBuilder.run {
            (SourceRecordExtractionTable.status eq PENDING) or
                ((SourceRecordExtractionTable.status eq FAILED) and
                    (SourceRecordExtractionTable.updatedAt lessEq retryBefore) and
                    (SourceRecordExtractionTable.attempts less maxAttempts)) or
                ((SourceRecordExtractionTable.status eq PROCESSING) and
                    (SourceRecordExtractionTable.updatedAt lessEq staleProcessingBefore))
        }

    /** Hands [recordIds] to claim [claimId] and counts the attempt. */
    private fun claim(recordIds: List<Int>, claimId: String, now: Long) {
        SourceRecordExtractionTable.update({ SourceRecordExtractionTable.sourceRecordId inList recordIds }) {
            it[status] = PROCESSING
            it[attempts] = attempts + 1
            it[SourceRecordExtractionTable.claimId] = claimId
            it[updatedAt] = now
        }
    }

    companion object {
        /**
         * Takes [recordIds] off the queue inside the caller's transaction, since the Episodes extracted from them are
         * being stored in it.
         */
        internal fun markExtracted(recordIds: Collection<Int>, now: Long) {
            SourceRecordExtractionTable.update({ SourceRecordExtractionTable.sourceRecordId inList recordIds }) {
                it[status] = EXTRACTED
                it[claimId] = null
                it[lastError] = null
                it[updatedAt] = now
            }
        }

        private const val MAX_ERROR_LENGTH = 2_000
    }
}
