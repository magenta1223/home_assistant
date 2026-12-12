package com.homeassistant.feature.memory.xmemory.usecase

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
import com.homeassistant.feature.memory.xmemory.usecase.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.episode.EpisodeSearcher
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
    fun `component statements come before the episodes with their saved time`() {
        val memory = Memory(
            components = listOf("likes tea" to east, "walks the dog daily" to north),
            episodes = listOf(Triple("cake pickup", 2_000L, nearEast), Triple("bought tea", 1_000L, east)),
        )

        assertEquals(
            """
            ## Components
            - likes tea
            - walks the dog daily
            ## Episodes
            - [savedAt=1970-01-01T00:00:01Z] bought tea
            - [savedAt=1970-01-01T00:00:02Z] cake pickup
            """.trimIndent(),
            memory.service().search(MEMBER, "question"),
        )
    }

    @Test
    fun `a search that finds nothing leaves out its section`() {
        val memory = Memory(episodes = listOf(Triple("cake pickup", 0L, east)))

        assertEquals("## Episodes\n- [savedAt=1970-01-01T00:00:00Z] cake pickup", memory.service().search(MEMBER, "question"))
    }

    @Test
    fun `reference keeps whole lines within eight thousand characters and drops a title left alone`() {
        val long = "x".repeat(7_000)
        val memory = Memory(
            components = listOf(long to east),
            episodes = listOf(Triple("y".repeat(2_000), 0L, east)),
        )

        assertEquals("## Components\n- $long", memory.service().search(MEMBER, "question"))
    }

    @Test
    fun `a section whose first entry exceeds the budget leaves no match`() {
        val memory = Memory(components = listOf("x".repeat(9_000) to east))

        assertEquals(XMemorySearchService.NO_MATCH, memory.service().search(MEMBER, "question"))
    }

    @Test
    fun `a user who can read nothing related gets no match`() {
        val memory = Memory(components = listOf("likes tea" to east), episodes = listOf(Triple("bought tea", 0L, east)))

        assertEquals(XMemorySearchService.NO_MATCH, memory.service().search(OUTSIDER, "question"))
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
        private val embeddings = object : EmbeddingGenerator {
            override val space = EmbeddingSpace("test", "passage:v1")
            override fun isAvailable() = true
            override fun embedDocument(text: String) = vectors.getValue(text)
            override fun embedQuery(text: String) = east
        }

        fun service() = XMemorySearchService(componentSearcher(), episodeSearcher()) { if (it == MEMBER) HOME else null }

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
                embeddings,
                PrepareComponentEmbedding(embeddings, object : ComponentEmbeddingRepository {
                    override fun find(key: ComponentEmbeddingKey) = stored[key]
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
                embeddings,
                PrepareEpisodeEmbedding(embeddings, object : EpisodeEmbeddingRepository {
                    override fun find(key: EpisodeEmbeddingKey) = stored[key]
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
