package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.usecase.XMemorySearchService
import com.homeassistant.feature.memory.xmemory.usecase.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.episode.EpisodeSearcher
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EpisodeRepositoryUseCaseIntegrationTest {
    private val member = UserId("member-1")

    /** The household of [userId]: these tests place only [member] in one. */
    private fun householdOf(userId: UserId): HouseholdId? = TEST_HOUSEHOLD.takeIf { userId == member }

    /** [userId] viewing memory as a member of the household these tests place them in. */
    private fun viewerOf(userId: UserId) = Viewer(userId, householdOf(userId))

    @Test
    fun `memory search reads only the components and episodes the user can see`() {
        withRepositories("component-search-integration") { db, stores ->
            val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
            val publicEpisode = stores.saveEpisode(db, member, "public", AccessControl.HOUSEHOLD)
            val otherRestrictedEpisode = stores.saveEpisode(
                db,
                UserId("member-2"),
                "other-restricted",
                AccessControl.restricted(listOf(UserId("member-2"))),
            )
            val hiddenEpisode = stores.saveEpisode(db, UserId("member-2"), "hidden", AccessControl.restricted(listOf(UserId("member-2"))))
            listOf(publicEpisode, otherRestrictedEpisode, hiddenEpisode).forEach {
                stores.components.save(EpisodeComponents(it.id, listOf("fact of ${it.content}")))
            }
            val texts = object : EmbeddingGenerator {
                override val space = EmbeddingSpace("test", "passage:v1")
                override fun isAvailable() = true
                override fun embedDocument(text: String) = east
                override fun embedQuery(text: String) = east
            }
            val search = ComponentSearcher(
                stores.components, stores.groups, texts,
                PrepareComponentEmbedding(texts, stores.componentEmbeddings),
            )

            val episodeSearch = EpisodeSearcher(
                stores.episodes,
                texts,
                PrepareEpisodeEmbedding(texts, stores.episodeEmbeddings),
            )

            val memory = XMemorySearchService(search, episodeSearch) { householdOf(it) }
            val reference = memory.search(member, "question")

            assertTrue(reference.contains(publicEpisode.content))
            assertFalse(reference.contains(otherRestrictedEpisode.content))
            assertFalse(reference.contains(hiddenEpisode.content))
            assertTrue(reference.lines().contains("- fact of ${publicEpisode.content}"))
        }
    }

    @Test
    fun `component storage preserves episode content and audience`() {
        withRepositories("component-placement-integration") { db, stores ->
            val access = AccessControl.restricted(listOf(UserId("other")))
            val episode = stores.saveEpisode(db, member, "incoming", access)
            val before = stores.episodes.findVisibleTo(viewerOf(UserId("other")))
            val (component) = stores.components.save(EpisodeComponents(episode.id, listOf("fact")))
            assertEquals(access, component.access)
            assertEquals(access, stores.components.findVisibleTo(viewerOf(UserId("other"))).single().access)
            assertEquals(before, stores.episodes.findVisibleTo(viewerOf(UserId("other"))))
        }
    }
    private inline fun <T> withRepositories(prefix: String, block: (SqliteDatabases, RepositoryStores) -> T): T {
        val databasePath = Files.createTempFile(prefix, ".db")
        return try {
            val db = DatabaseFactory.init(databasePath.toString())
            block(db, RepositoryFactory.create(db))
        } finally {
            Files.deleteIfExists(databasePath)
        }
    }

    private fun RepositoryStores.saveEpisode(
        db: SqliteDatabases,
        userId: UserId,
        content: String,
        access: AccessControl,
    ): Episode {
        val sourceRecords = SourceRecordRepositoryImpl(db)
        val evidence = assertIs<SourceRecordSaveResult.Saved>(sourceRecords.save(
            SourceDescriptor(type = "test", name = content),
            listOf(SourceRecordDraft(content, content)), SUBMITTER, TEST_HOUSEHOLD,
            access,
        )).newRecords.single()
        val proposal = EpisodeProposal(
                title = "title",
                content = content,
                evidenceIds = listOf(evidence.id),
            )
        return episodes.save(EpisodeBatch(
            userId,
            listOf(proposal),
            sourceRecords.memoryRecordsOf(listOf(evidence.id)),
        )).single()
    }
}

private val SUBMITTER = UserId("submitter")
