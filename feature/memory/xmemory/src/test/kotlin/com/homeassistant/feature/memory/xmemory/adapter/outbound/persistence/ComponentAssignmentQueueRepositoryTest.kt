package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.selectAll
import java.nio.file.Files
import kotlin.test.*

class ComponentAssignmentQueueRepositoryTest {
    private val sources = TestSourceRecords()

    private val user = UserId("owner")

    @Test fun `saving an episode queues it for assignment`() = withDatabase { db ->
        val (episode) = seedEpisodes(db, "first", "화분 물주기")
        val task = ComponentAssignmentQueueRepository(db).claimReady(10, now = 0, retryBefore = 0, staleProcessingBefore = -1, maxAttempts = 5).single()
        assertEquals(episode, task.episode.id)
        assertEquals("화분 물주기", task.episode.content)
        assertEquals(AccessControl.restricted(listOf(user)), task.episode.access)
        assertEquals(TEST_HOUSEHOLD, task.household)
        assertEquals(1, task.attempt)
        assertEquals(QueueRow("PROCESSING", 1, null), queueRow(db, episode))
    }

    @Test fun `a failed episode waits for the retry delay and stops after the attempt limit`() = withDatabase { db ->
        val (episode) = seedEpisodes(db, "first", "a")
        val queue = ComponentAssignmentQueueRepository(db)
        repeat(2) { attempt ->
            val task = queue.claimReady(10, now = 1_000L * attempt, retryBefore = 1_000L * attempt, staleProcessingBefore = 0, maxAttempts = 2).single()
            assertTrue(queue.markFailed(task.taskId, task.attempt, "invalid decision", now = 1_000L * attempt))
            assertTrue(queue.claimReady(10, now = 1_000L * attempt, retryBefore = 1_000L * attempt - 1, staleProcessingBefore = 0, maxAttempts = 2).isEmpty())
        }
        assertTrue(queue.claimReady(10, now = 10_000L, retryBefore = 10_000L, staleProcessingBefore = 0, maxAttempts = 2).isEmpty())
        assertEquals(QueueRow("FAILED", 2, "invalid decision"), queueRow(db, episode))
    }

    @Test fun `a stale claim cannot complete after the work was reclaimed`() = withDatabase { db ->
        seedEpisodes(db, "first", "a")
        val queue = ComponentAssignmentQueueRepository(db)
        val stale = queue.claimReady(10, now = 0, retryBefore = 0, staleProcessingBefore = -1, maxAttempts = 5).single()
        val fresh = queue.claimReady(10, now = 1_000, retryBefore = 0, staleProcessingBefore = 0, maxAttempts = 5).single()
        assertFalse(queue.markCompleted(stale.taskId, stale.attempt, now = 1_000))
        assertTrue(queue.markCompleted(fresh.taskId, fresh.attempt, now = 1_000))
    }

    @Test fun `an episode extracted before its queue task completed is completed on claim`() = withDatabase { db ->
        val (episode) = seedEpisodes(db, "first", "a")
        ComponentRepositoryImpl(db).save(EpisodeComponents(episode, emptyList()))
        assertTrue(ComponentAssignmentQueueRepository(db).claimReady(10, now = 0, retryBefore = 0, staleProcessingBefore = -1, maxAttempts = 5).isEmpty())
        assertEquals(QueueRow("COMPLETED", 0, null), queueRow(db, episode))
    }

    private data class QueueRow(val status: String, val attempts: Int, val lastError: String?)

    private fun queueRow(db: SqliteDatabases, episodeId: Int): QueueRow? = db.write {
        ComponentAssignmentQueueTable.selectAll().where { ComponentAssignmentQueueTable.episodeId eq episodeId }.singleOrNull()?.let {
            QueueRow(it[ComponentAssignmentQueueTable.status], it[ComponentAssignmentQueueTable.attempts], it[ComponentAssignmentQueueTable.lastError])
        }
    }

    private fun seedEpisodes(db: SqliteDatabases, key: String, vararg contents: String): List<Int> {
        val record = sources.store(contents.joinToString(), SUBMITTER, AccessControl.restricted(listOf(user)), source = MemorySourceDescriptor("test", key))
        return EpisodeRepositoryImpl(db).save(EpisodeBatch(user, contents.map { content ->
           EpisodeProposal("title", content, listOf(record.id))
        }, sources.memoryRecordsOf(listOf(record.id)))).map { it.id }
    }

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("component-assignment-queue", ".db")
        try { block(DatabaseFactory.init(path.toString())) }
        finally { Files.deleteIfExists(path) }
    }
}

private val SUBMITTER = UserId("submitter")
