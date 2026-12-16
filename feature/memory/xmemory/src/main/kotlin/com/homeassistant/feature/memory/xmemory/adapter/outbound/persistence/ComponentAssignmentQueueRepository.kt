package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.COMPLETED
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.FAILED
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.PENDING
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueTable.PROCESSING
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentTask
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.platform.persistence.claimable
import com.homeassistant.platform.persistence.failureReason
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import org.jetbrains.exposed.v1.core.*
import org.jetbrains.exposed.v1.jdbc.*

/** Keeps in [db] the Episodes waiting to be assigned to Components. */
class ComponentAssignmentQueueRepository(private val db: SqliteDatabases) : ComponentAssignmentQueue {
    override fun addNew(episodeIds: List<Int>, now: Long) {
        db.write {
            ComponentAssignmentQueueTable.batchInsert(episodeIds, ignore = true) { episodeId ->
                this[ComponentAssignmentQueueTable.episodeId] = episodeId
                this[ComponentAssignmentQueueTable.status] = PENDING
                this[ComponentAssignmentQueueTable.attempts] = 0
                this[ComponentAssignmentQueueTable.lastError] = null
                this[ComponentAssignmentQueueTable.updatedAt] = now
            }
        }
    }

    override fun claimReady(limit: Int, now: Long, window: ClaimWindow): List<ComponentAssignmentTask> = db.write {
        require(limit > 0)
        val ready = claimable(ComponentAssignmentQueueTable.status, ComponentAssignmentQueueTable.updatedAt, ComponentAssignmentQueueTable.attempts, window)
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
        transition(taskId, expectedAttempt, FAILED, failureReason(error), now)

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
}
