package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.COMPLETED
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.FAILED
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.PENDING
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.PROCESSING
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentTask
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import org.jetbrains.exposed.sql.*

/** Keeps in [db] the Episodes waiting to be assigned to Components. */
class ComponentAssignmentQueueRepository(private val db: SqliteDatabases) : ComponentAssignmentQueue {
    override fun claimReady(
        limit: Int,
        now: Long,
        retryBefore: Long,
        staleProcessingBefore: Long,
        maxAttempts: Int,
    ): List<ComponentAssignmentTask> = db.write {
        require(limit > 0 && maxAttempts > 0)
        val ready = readyCondition(retryBefore, staleProcessingBefore, maxAttempts)
        val rows = (ComponentAssignmentQueueTable innerJoin EpisodeTable).selectAll()
            .where { ready }
            .orderBy(ComponentAssignmentQueueTable.id)
            .limit(limit)
            .toList()
        rows.mapNotNull { row ->
            val taskId = row[ComponentAssignmentQueueTable.id]
            val episodeId = row[ComponentAssignmentQueueTable.episodeId]
            if (isExtracted(episodeId)) {
                ComponentAssignmentQueueTable.update({ ComponentAssignmentQueueTable.id eq taskId }) {
                    it[status] = COMPLETED
                    it[lastError] = null
                    it[updatedAt] = now
                }
                return@mapNotNull null
            }
            val attempt = row[ComponentAssignmentQueueTable.attempts] + 1
            val claimed = ComponentAssignmentQueueTable.update({ (ComponentAssignmentQueueTable.id eq taskId) and ready }) {
                it[status] = PROCESSING
                it[attempts] = attempt
                it[updatedAt] = now
            }
            if (claimed == 0) return@mapNotNull null
            val episode = with(EpisodeRepositoryImpl(this@ComponentAssignmentQueueRepository.db)) { row.toEpisode() }
            ComponentAssignmentTask(taskId, attempt, episode, HouseholdId(row[EpisodeTable.householdId]))
        }
    }

    override fun markCompleted(taskId: Int, expectedAttempt: Int, now: Long): Boolean =
        transition(taskId, expectedAttempt, COMPLETED, null, now)

    override fun markFailed(taskId: Int, expectedAttempt: Int, error: String, now: Long): Boolean =
        transition(taskId, expectedAttempt, FAILED, error.take(MAX_ERROR_LENGTH), now)

    private fun transition(taskId: Int, expectedAttempt: Int, next: String, error: String?, now: Long): Boolean =
        db.write {
            ComponentAssignmentQueueTable.update({
                (ComponentAssignmentQueueTable.id eq taskId) and
                    (ComponentAssignmentQueueTable.status eq PROCESSING) and
                    (ComponentAssignmentQueueTable.attempts eq expectedAttempt)
            }) {
                it[status] = next
                it[lastError] = error
                it[updatedAt] = now
            } == 1
        }

    private fun isExtracted(episodeId: Int): Boolean =
        ComponentExtractionTable.select(ComponentExtractionTable.episodeId).where { ComponentExtractionTable.episodeId eq episodeId }.any()

    private fun readyCondition(retryBefore: Long, staleProcessingBefore: Long, maxAttempts: Int): Op<Boolean> =
        SqlExpressionBuilder.run {
            (ComponentAssignmentQueueTable.status eq PENDING) or
                ((ComponentAssignmentQueueTable.status eq FAILED) and
                    (ComponentAssignmentQueueTable.updatedAt lessEq retryBefore) and
                    (ComponentAssignmentQueueTable.attempts less maxAttempts)) or
                ((ComponentAssignmentQueueTable.status eq PROCESSING) and
                    (ComponentAssignmentQueueTable.updatedAt lessEq staleProcessingBefore))
        }

    companion object {
        /** Adds the queue row for an episode inside the caller's transaction; an existing row is kept. */
        internal fun enqueue(episodeId: Int, now: Long) {
            ComponentAssignmentQueueTable.insertIgnore {
                it[ComponentAssignmentQueueTable.episodeId] = episodeId
                it[status] = PENDING
                it[attempts] = 0
                it[lastError] = null
                it[updatedAt] = now
            }
        }

        private const val MAX_ERROR_LENGTH = 2_000
    }
}
