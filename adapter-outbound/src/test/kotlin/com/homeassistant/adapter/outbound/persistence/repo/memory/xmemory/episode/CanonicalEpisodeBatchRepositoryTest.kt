package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.ComponentAssignmentOutboxTable
import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.adapter.outbound.persistence.repo.memoryViewerOf
import com.homeassistant.adapter.outbound.persistence.repo.queueForExtraction
import com.homeassistant.feature.identity.adapter.outbound.persistence.HouseholdRepositoryImpl
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.selectAll
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CanonicalEpisodeBatchRepositoryTest {
    @Test
    fun `second episode failure rolls back episodes evidence outbox and extraction mark`() = withDatabase("batch-rollback") { db ->
        val sourceRecords = SourceRecordRepositoryImpl(db)
        val records = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(SOURCE, listOf(draft("one"), draft("two")), SUBMITTER, TEST_HOUSEHOLD)).newRecords
        db.queueForExtraction(records.map { it.id })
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
                db.memoryRecordsOf(records.map { it.id }),
            ))
        }

        assertTrue(repository.findVisibleTo(db.memoryViewerOf(USER)).isEmpty())
        assertEquals(0L, db.write { ComponentAssignmentOutboxTable.selectAll().count() })
        assertEquals(records.map { it.id }, waitingRecordIds(db))
    }

    @Test
    fun `retry reuses exact episodes while different content or evidence is preserved`() =
        withDatabase("batch-idempotency") { db ->
            val sourceRecords = SourceRecordRepositoryImpl(db)
            val records = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(SOURCE, listOf(draft("one"), draft("two")), SUBMITTER, TEST_HOUSEHOLD)).newRecords
            db.queueForExtraction(records.map { it.id })
            val repository = EpisodeRepositoryImpl(db)
            val firstRequest = listOf(item("stable-key", proposal("same", records[0].id)))

            val first = repository.save(EpisodeBatch(USER, firstRequest, db.memoryRecordsOf(records.map { it.id })))
            val retried = repository.save(EpisodeBatch(USER, firstRequest, db.memoryRecordsOf(records.map { it.id })))
            val variants = repository.save(EpisodeBatch(
                USER,
                listOf(
                    item("different-evidence", proposal("same", records[1].id)),
                    item(
                        "different-content",
                        proposal("another fact", records[0].id),
                    ),
                ),
                db.memoryRecordsOf(records.map { it.id }),
            ))

            assertEquals(first.single().id, retried.single().id)
            assertEquals(3, repository.findVisibleTo(db.memoryViewerOf(USER)).size)
            assertEquals(2, variants.size)
            assertEquals(3L, db.write { ComponentAssignmentOutboxTable.selectAll().count() })
            assertEquals(emptyList(), waitingRecordIds(db))
        }

    private fun item(key: String, proposal: EpisodeProposal) = proposal

    private fun proposal(content: String, evidenceId: Int) = EpisodeProposal(
        title = "title",
        content = content,
        evidenceIds = listOf(evidenceId),
    )

    private fun draft(key: String) = SourceRecordDraft(key, "content-$key")

    /** The ids of the records still waiting for xMemory extraction. */
    private fun waitingRecordIds(db: SqliteDatabases): List<Int> =
        EpisodeExtractionQueueRepository(db).claimNext(now = 0, retryBefore = 0, staleProcessingBefore = -1, maxAttempts = 5)
            ?.recordIds.orEmpty()

    private inline fun withDatabase(prefix: String, block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile(prefix, ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            HouseholdRepositoryImpl(db).save(HouseholdMembership(HouseholdId("household-1"), USER, 0, HouseholdRole.MEMBER))
            block(db)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val USER = UserId("member-1")
        val SOURCE = SourceDescriptor("test", "source")
    }
}

private val SUBMITTER = UserId("submitter")
