package com.homeassistant.feature.memory.xmemory.usecase

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import com.homeassistant.feature.memory.xmemory.collaborator.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.episode.EpisodeSearcher
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChange
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.StoredGroup
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals

class XMemorySearchServiceTest {
    private val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
    private val north = EmbeddingVector.normalized(listOf(0.0, 1.0))
    private val nearEast = EmbeddingVector.normalized(listOf(1.0, 0.2))

    @Test
    fun `finds the matched component statements and the nearest episodes with their saved time`() {
        val memory = Memory(
            components = listOf("likes tea" to east, "walks the dog daily" to north),
            episodes = listOf(Triple("cake pickup", 2_000L, nearEast), Triple("bought tea", 1_000L, east)),
        )

        assertEquals(
            MemorySearchResult(
                statements = listOf("likes tea", "walks the dog daily"),
                episodes = listOf(FoundEpisode("bought tea", 1_000L), FoundEpisode("cake pickup", 2_000L)),
            ),
            memory.service().search(MEMBER, "question"),
        )
    }

    @Test
    fun `the trimmed question is embedded once for both searches`() {
        val memory = Memory(components = listOf("likes tea" to east), episodes = listOf(Triple("bought tea", 0L, east)))

        memory.service().search(MEMBER, "  question  ")

        assertEquals(listOf("question"), memory.queries)
    }

    @Test
    fun `a user who can read nothing related finds nothing`() {
        val memory = Memory(components = listOf("likes tea" to east), episodes = listOf(Triple("bought tea", 0L, east)))

        assertEquals(MemorySearchResult(emptyList(), emptyList()), memory.service().search(OUTSIDER, "question"))
    }

    /** Components and Episodes only [MEMBER] can read, each embedded at its given vector; every query embeds east. */
    private inner class Memory(
        components: List<Pair<String, EmbeddingVector>> = emptyList(),
        episodes: List<Triple<String, Long, EmbeddingVector>> = emptyList(),
    ) {
        private val vectors = components.toMap() + episodes.associate { (content, _, vector) -> content to vector }
        private val storedComponents = components.mapIndexed { index, (statement, _) ->
            Component(index + 1, statement, index + 1, AccessControl.HOUSEHOLD, HouseholdId("household-1"))
        }
        private val storedEpisodes = episodes.mapIndexed { index, (content, savedAt, _) ->
            Episode(index + 1, "creator", "title", content, AccessControl.HOUSEHOLD, listOf(1), savedAt)
        }
        val queries = mutableListOf<String>()
        private val embeddings = object : EmbeddingGenerator {
            override val space = EmbeddingSpace("test", "passage:v1")
            override fun isAvailable() = true
            override fun embedDocument(text: String) = vectors.getValue(text)
            override fun embedQuery(text: String) = east.also { queries.add(text) }
        }

        fun service() = XMemorySearchService(componentSearcher(), episodeSearcher(), embeddings) { if (it == MEMBER) HOME else null }

        private fun componentSearcher(): ComponentSearcher {
            val stored = mutableMapOf<ComponentEmbeddingKey, Embedding<ComponentEmbeddingKey>>()
            return ComponentSearcher(
                object : ComponentRepository {
                    override fun findCovering(access: AccessControl, household: HouseholdId) = error("search never reads coverage")
                    override fun findVisibleTo(viewer: Viewer) = if (viewer == MEMBER_VIEWER) storedComponents else emptyList()
                    override fun findUngroupedAfter(afterId: Int, limit: Int) = error("search never places Components")
                    override fun save(extraction: EpisodeComponents) = error("search never saves Components")
                },
                object : GroupRepository {
                    override fun findSnapshot(household: HouseholdId) = error("search never reads the snapshot")
                    override fun findGroupedHouseholds() = error("search never merges")
                    override fun findVisibleTo(viewer: Viewer) = emptyList<StoredGroup>()
                    override fun save(change: GroupChange) = error("search never saves Groups")
                },
                PrepareComponentEmbedding(embeddings, object : ComponentEmbeddingRepository {
                    override fun findAll(keys: Collection<ComponentEmbeddingKey>) = keys.mapNotNull { stored[it] }
                    override fun save(embedding: Embedding<ComponentEmbeddingKey>) = stored.getOrPut(embedding.key) { embedding }
                }),
            )
        }

        private fun episodeSearcher(): EpisodeSearcher {
            val stored = mutableMapOf<EpisodeEmbeddingKey, Embedding<EpisodeEmbeddingKey>>()
            return EpisodeSearcher(
                object : EpisodeRepository {
                    override fun findVisibleTo(viewer: Viewer) = if (viewer == MEMBER_VIEWER) storedEpisodes else emptyList()
                    override fun save(batch: EpisodeBatch) = error("search never saves episodes")
                },
                PrepareEpisodeEmbedding(embeddings, object : EpisodeEmbeddingRepository {
                    override fun findAll(keys: Collection<EpisodeEmbeddingKey>) = keys.mapNotNull { stored[it] }
                    override fun save(embedding: Embedding<EpisodeEmbeddingKey>) = stored.getOrPut(embedding.key) { embedding }
                }),
            )
        }
    }

    private companion object {
        val MEMBER = UserId("member-1")
        val OUTSIDER = UserId("outsider")
        val HOME = HouseholdId("household-1")
        val MEMBER_VIEWER = Viewer(MEMBER, HOME)
    }
}
