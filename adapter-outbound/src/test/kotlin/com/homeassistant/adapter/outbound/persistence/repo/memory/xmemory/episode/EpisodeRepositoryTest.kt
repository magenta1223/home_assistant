package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.adapter.outbound.persistence.repo.memoryViewerOf
import com.homeassistant.feature.identity.adapter.outbound.persistence.HouseholdRepositoryImpl
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class EpisodeRepositoryTest {
    @Test
    fun `stores the title and one creation time and reads them from an existing episode`() {
        val databasePath = Files.createTempFile("episode-created-at", ".db")
        try {
            val database = DatabaseFactory.init(databasePath.toString())
            val sourceRecords = SourceRecordRepositoryImpl(database)
            val createdAt = Instant.parse("2026-08-08T01:02:03Z")
            val episodes = EpisodeRepositoryImpl(database, Clock.fixed(createdAt, ZoneOffset.UTC))
            val userId = UserId("member-1")
            HouseholdRepositoryImpl(database).save(HouseholdMembership(HouseholdId("household-1"), userId, 0, HouseholdRole.MEMBER))
            val record = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(
                SourceDescriptor(type = "test", name = "created-at"),
                listOf(SourceRecordDraft("episode", "episode")), SUBMITTER, TEST_HOUSEHOLD,
            )).newRecords.single()

            val saved = episodes.save(episodeProposal(record.id, "episode"), userId, sourceRecords)
            val laterReader = EpisodeRepositoryImpl(
                database,
                Clock.fixed(Instant.parse("2027-01-01T00:00:00Z"), ZoneOffset.UTC),
            )
            val stored = laterReader.findVisibleTo(database.memoryViewerOf(userId)).single()

            assertEquals(createdAt.toEpochMilli(), saved.createdAt)
            assertEquals(saved.createdAt, stored.createdAt)
            assertEquals("title", stored.title)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    @Test
    fun `restricted episode is visible to every selected user and nobody else`() {
        val databasePath = Files.createTempFile("private-episode", ".db")
        try {
            val database = DatabaseFactory.init(databasePath.toString())
            val sourceRecords = SourceRecordRepositoryImpl(database)
            val episodes = EpisodeRepositoryImpl(database)
            val uploader = UserId("member-1")
            val participant = UserId("member-2")
            val otherMember = UserId("member-3")
            val record = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(
                SourceDescriptor(type = "test", name = "visibility"),
                listOf(SourceRecordDraft("private", "private")), SUBMITTER, TEST_HOUSEHOLD,
                AccessControl.restricted(listOf(uploader, participant)),
            )).newRecords.single()
            episodes.save(
                episodeProposal(record.id, "private"),
                uploader,
                sourceRecords,
            )

            assertEquals(1, episodes.findVisibleTo(database.memoryViewerOf(uploader)).size)
            assertEquals(1, episodes.findVisibleTo(database.memoryViewerOf(participant)).size)
            assertEquals(0, episodes.findVisibleTo(database.memoryViewerOf(otherMember)).size)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    @Test
    fun `episode backed by multiple sources receives their viewer intersection`() {
        val databasePath = Files.createTempFile("episode-access-intersection", ".db")
        try {
            val database = DatabaseFactory.init(databasePath.toString())
            val sourceRecords = SourceRecordRepositoryImpl(database)
            val episodes = EpisodeRepositoryImpl(database)
            val member1 = UserId("member-1")
            val member2 = UserId("member-2")
            val member3 = UserId("member-3")
            val first = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(
                SourceDescriptor("test", "first"),
                listOf(SourceRecordDraft("first", "first")), SUBMITTER, TEST_HOUSEHOLD,
                AccessControl.restricted(listOf(member1, member2)),
            )).newRecords.single()
            val second = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(
                SourceDescriptor("test", "second"),
                listOf(SourceRecordDraft("second", "second")), SUBMITTER, TEST_HOUSEHOLD,
                AccessControl.restricted(listOf(member2, member3)),
            )).newRecords.single()
            val proposal = episodeProposal(first.id, "combined").copy(evidenceIds = listOf(first.id, second.id))

            episodes.save(proposal, member1, sourceRecords)

            assertEquals(0, episodes.findVisibleTo(database.memoryViewerOf(member1)).size)
            assertEquals(1, episodes.findVisibleTo(database.memoryViewerOf(member2)).size)
            assertEquals(0, episodes.findVisibleTo(database.memoryViewerOf(member3)).size)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    private fun episodeProposal(evidenceId: Int, content: String) = EpisodeProposal(
        title = "title",
        content = content,
        evidenceIds = listOf(evidenceId),
    )

    private fun EpisodeRepositoryImpl.save(proposal: EpisodeProposal, createdBy: UserId, sourceRecords: SourceRecordRepository) =
        save(EpisodeBatch(createdBy, listOf(proposal), sourceRecords.memoryRecordsOf(proposal.evidenceIds))).single()
}

private val SUBMITTER = UserId("submitter")
