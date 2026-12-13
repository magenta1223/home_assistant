package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeRepositoryTest {
    @Test
    fun `stores the title and one creation time and reads them from an existing episode`() {
        val databasePath = Files.createTempFile("episode-created-at", ".db")
        try {
            val database = DatabaseFactory.init(databasePath.toString())
            val sourceRecords = TestSourceRecords()
            val createdAt = Instant.parse("2026-08-08T01:02:03Z")
            val episodes = EpisodeRepositoryImpl(database, Clock.fixed(createdAt, ZoneOffset.UTC))
            val userId = UserId("member-1")
            val record = sourceRecords.store("episode", SUBMITTER, source = MemorySourceDescriptor(type = "test", name = "created-at"))

            val saved = episodes.save(episodeProposal(record.id, "episode"), userId, sourceRecords)
            val laterReader = EpisodeRepositoryImpl(
                database,
                Clock.fixed(Instant.parse("2027-01-01T00:00:00Z"), ZoneOffset.UTC),
            )
            val stored = laterReader.findVisibleTo(householdMemberViewer(userId)).single()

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
            val sourceRecords = TestSourceRecords()
            val episodes = EpisodeRepositoryImpl(database)
            val uploader = UserId("member-1")
            val participant = UserId("member-2")
            val otherMember = UserId("member-3")
            val record = sourceRecords.store("private", SUBMITTER, AccessControl.restricted(listOf(uploader, participant)), source = MemorySourceDescriptor(type = "test", name = "visibility"))
            episodes.save(
                episodeProposal(record.id, "private"),
                uploader,
                sourceRecords,
            )

            assertEquals(1, episodes.findVisibleTo(outsiderViewer(uploader)).size)
            assertEquals(1, episodes.findVisibleTo(outsiderViewer(participant)).size)
            assertEquals(0, episodes.findVisibleTo(outsiderViewer(otherMember)).size)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    @Test
    fun `episode backed by multiple sources receives their viewer intersection`() {
        val databasePath = Files.createTempFile("episode-access-intersection", ".db")
        try {
            val database = DatabaseFactory.init(databasePath.toString())
            val sourceRecords = TestSourceRecords()
            val episodes = EpisodeRepositoryImpl(database)
            val member1 = UserId("member-1")
            val member2 = UserId("member-2")
            val member3 = UserId("member-3")
            val first = sourceRecords.store("first", SUBMITTER, AccessControl.restricted(listOf(member1, member2)), source = MemorySourceDescriptor("test", "first"))
            val second = sourceRecords.store("second", SUBMITTER, AccessControl.restricted(listOf(member2, member3)), source = MemorySourceDescriptor("test", "second"))
            val proposal = episodeProposal(first.id, "combined").copy(evidenceIds = listOf(first.id, second.id))

            episodes.save(proposal, member1, sourceRecords)

            assertEquals(0, episodes.findVisibleTo(outsiderViewer(member1)).size)
            assertEquals(1, episodes.findVisibleTo(outsiderViewer(member2)).size)
            assertEquals(0, episodes.findVisibleTo(outsiderViewer(member3)).size)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    private fun episodeProposal(evidenceId: Int, content: String) = EpisodeProposal(
        title = "title",
        content = content,
        evidenceIds = listOf(evidenceId),
    )

    private fun EpisodeRepositoryImpl.save(proposal: EpisodeProposal, createdBy: UserId, sourceRecords: TestSourceRecords) =
        save(EpisodeBatch(createdBy, listOf(proposal), sourceRecords.memoryRecordsOf(proposal.evidenceIds))).single()
}

private val SUBMITTER = UserId("submitter")
