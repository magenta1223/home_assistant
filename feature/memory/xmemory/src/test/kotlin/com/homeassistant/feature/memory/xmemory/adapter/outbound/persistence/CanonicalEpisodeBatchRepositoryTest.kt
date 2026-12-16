package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class CanonicalEpisodeBatchRepositoryTest {
    private val sources = TestSourceRecords()

    @Test
    fun `second episode failure rolls back episodes evidence assignment queue and extraction mark`() = withDatabase("batch-rollback") { db ->
        val records = listOf(sources.store("content-one", SUBMITTER, source = SOURCE), sources.store("content-two", SUBMITTER, source = SOURCE))
        sources.queueForExtraction(db, records.map { it.id })
        db.write {
            exec(
                """
                CREATE TRIGGER fail_second_episode
                BEFORE INSERT ON episodes
                WHEN NEW.content = 'fail'
                BEGIN SELECT RAISE(ABORT, 'forced second insert failure'); END
                """.trimIndent(),
            )
        }
        val repository = EpisodeRepositoryImpl(db)

        assertFails {
            repository.save(EpisodeBatch(
                USER,
                listOf(
                    proposal("ok", records[0].id),
                    proposal("fail", records[1].id),
                ),
                sources.memoryRecordsOf(records.map { it.id }),
            ))
        }

        assertTrue(repository.findVisibleTo(householdMemberViewer(USER)).isEmpty())
        assertEquals(0L, db.write { ComponentAssignmentQueueTable.selectAll().count() })
        assertEquals(records.map { it.id }, waitingRecordIds(db))
    }

    @Test
    fun `retry reuses exact episodes while different content or evidence is preserved`() =
        withDatabase("batch-idempotency") { db ->
            val records = listOf(sources.store("content-one", SUBMITTER, source = SOURCE), sources.store("content-two", SUBMITTER, source = SOURCE))
            sources.queueForExtraction(db, records.map { it.id })
            val repository = EpisodeRepositoryImpl(db)
            val firstRequest = listOf(item("stable-key", proposal("same", records[0].id)))

            val first = repository.save(EpisodeBatch(USER, firstRequest, sources.memoryRecordsOf(records.map { it.id })))
            val retried = repository.save(EpisodeBatch(USER, firstRequest, sources.memoryRecordsOf(records.map { it.id })))
            val variants = repository.save(EpisodeBatch(
                USER,
                listOf(
                    item("different-evidence", proposal("same", records[1].id)),
                    item(
                        "different-content",
                        proposal("another fact", records[0].id),
                    ),
                ),
                sources.memoryRecordsOf(records.map { it.id }),
            ))

            assertEquals(first.single().id, retried.single().id)
            assertEquals(3, repository.findVisibleTo(householdMemberViewer(USER)).size)
            assertEquals(2, variants.size)
            assertEquals(3L, db.write { ComponentAssignmentQueueTable.selectAll().count() })
            assertEquals(emptyList(), waitingRecordIds(db))
        }

    private fun item(key: String, proposal: EpisodeProposal) = proposal

    private fun proposal(content: String, evidenceId: Int) = EpisodeProposal(
        title = "title",
        content = content,
        evidenceIds = listOf(evidenceId),
    )


    /** The ids of the records still waiting for xMemory extraction. */
    private fun waitingRecordIds(db: SqliteDatabases): List<Int> =
        EpisodeExtractionQueueRepository(db).claimNext(now = 0, window = ClaimWindow(0, -1, 5))
            ?.recordIds.orEmpty()

    private inline fun withDatabase(prefix: String, block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile(prefix, ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            block(db)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val USER = UserId("member-1")
        val SOURCE = MemorySourceDescriptor("test", "source")
    }
}

private val SUBMITTER = UserId("submitter")
