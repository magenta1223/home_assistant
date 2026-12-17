package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.collaborator.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.episode.EpisodeSearcher
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.usecase.XMemorySearchService
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EpisodeRepositoryUseCaseIntegrationTest {
    private val sources = TestSourceRecords()

    private val member = UserId("member-1")

    /** The household of [userId]: these tests place only [member] in one. */
    private fun householdOf(userId: UserId): HouseholdId? = TEST_HOUSEHOLD.takeIf { userId == member }

    /** [userId] viewing memory as a member of the household these tests place them in. */
    private fun viewerOf(userId: UserId) = Viewer(userId, householdOf(userId))

    @Test
    fun `memory search reads only the components and episodes the user can see`() {
        withDatabase("component-search-integration") { db ->
            val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
            val publicEpisode = db.saveEpisode(member, "public", AccessControl.HOUSEHOLD)
            val otherRestrictedEpisode = db.saveEpisode(
                UserId("member-2"),
                "other-restricted",
                AccessControl.restricted(listOf(UserId("member-2"))),
            )
            val hiddenEpisode = db.saveEpisode(UserId("member-2"), "hidden", AccessControl.restricted(listOf(UserId("member-2"))))
            listOf(publicEpisode, otherRestrictedEpisode, hiddenEpisode).forEach {
                ComponentRepositoryImpl(db).save(EpisodeComponents(it.id, listOf("fact of ${it.content}")))
            }
            val texts = object : EmbeddingGenerator {
                override val space = EmbeddingSpace("test", "passage:v1")
                override fun isAvailable() = true
                override fun embedDocument(text: String) = east
                override fun embedQuery(text: String) = east
            }
            val search = ComponentSearcher(
                ComponentRepositoryImpl(db), GroupRepositoryImpl(db), texts,
                PrepareComponentEmbedding(texts, ComponentEmbeddingRepositoryImpl(db)),
            )

            val episodeSearch = EpisodeSearcher(
                EpisodeRepositoryImpl(db),
                texts,
                PrepareEpisodeEmbedding(texts, EpisodeEmbeddingRepositoryImpl(db)),
            )

            val memory = XMemorySearchService(search, episodeSearch) { householdOf(it) }
            val found = memory.search(member, "question")

            val contents = found.episodes.map { it.content }
            assertTrue(contents.contains(publicEpisode.content))
            assertFalse(contents.contains(otherRestrictedEpisode.content))
            assertFalse(contents.contains(hiddenEpisode.content))
            assertTrue(found.statements.contains("fact of ${publicEpisode.content}"))
        }
    }

    @Test
    fun `component storage preserves episode content and audience`() {
        withDatabase("component-placement-integration") { db ->
            val access = AccessControl.restricted(listOf(UserId("other")))
            val episode = db.saveEpisode(member, "incoming", access)
            val before = EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(UserId("other")))
            val (component) = ComponentRepositoryImpl(db).save(EpisodeComponents(episode.id, listOf("fact")))
            assertEquals(access, component.access)
            assertEquals(access, ComponentRepositoryImpl(db).findVisibleTo(viewerOf(UserId("other"))).single().access)
            assertEquals(before, EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(UserId("other"))))
        }
    }
    private inline fun <T> withDatabase(prefix: String, block: (SqliteDatabases) -> T): T {
        val databasePath = Files.createTempFile(prefix, ".db")
        return try {
            val db = DatabaseFactory.init(databasePath.toString())
            block(db)
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    private fun SqliteDatabases.saveEpisode(
        userId: UserId,
        content: String,
        access: AccessControl,
    ): Episode {
        val evidence = sources.store(content, SUBMITTER, access, source = MemorySourceDescriptor(type = "test", name = content))
        val proposal = EpisodeProposal(
                title = "title",
                content = content,
                evidenceIds = listOf(evidence.id),
            )
        return EpisodeRepositoryImpl(this).save(EpisodeBatch(
            userId,
            listOf(proposal),
            sources.memoryRecordsOf(listOf(evidence.id)),
        )).single()
    }
}

private val SUBMITTER = UserId("submitter")
