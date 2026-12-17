package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import kotlin.test.*

class EpisodeSearcherTest {
    private val user = Viewer(UserId("a"), HouseholdId("household-1"))
    private val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
    private val north = EmbeddingVector.normalized(listOf(0.0, 1.0))
    private val nearEast = EmbeddingVector.normalized(listOf(1.0, 0.2))

    @Test
    fun `readable episodes come nearest the question first, up to the limit`() {
        val fixture = Fixture(mapOf("north" to north, "east" to east, "near east" to nearEast))

        val matches = fixture.searcher(limit = 2).search(user, "  question  ")

        assertEquals(listOf("question"), fixture.queries)
        assertEquals(listOf(2, 3), matches.map { it.id })
    }

    @Test
    fun `an episode is embedded once and then read from the store`() {
        val fixture = Fixture(mapOf("east" to east))

        fixture.searcher().search(user, "q")
        fixture.searcher().search(user, "q")

        assertEquals(listOf("east"), fixture.generated)
    }

    @Test
    fun `no readable episode needs no embedding`() {
        val empty = Fixture(emptyMap())
        assertTrue(empty.searcher().search(user, "q").isEmpty())
        assertTrue(empty.queries.isEmpty())
    }

    private inner class Fixture(private val vectors: Map<String, EmbeddingVector>) {
        val queries = mutableListOf<String>()
        val generated = mutableListOf<String>()
        private val stored = mutableMapOf<EpisodeEmbeddingKey, Embedding<EpisodeEmbeddingKey>>()
        private val episodes = vectors.keys.mapIndexed { index, content ->
            Episode(index + 1, "creator", "title", content, AccessControl.HOUSEHOLD, listOf(1), (index + 1).toLong())
        }

        private val embeddings = object : EmbeddingGenerator {
            override val space = EmbeddingSpace("test", "passage:v1")
            override fun isAvailable() = true
            override fun embedDocument(text: String) = vectors.getValue(text).also { generated.add(text) }
            override fun embedQuery(text: String): EmbeddingVector { queries.add(text); return east }
        }

        fun searcher(limit: Int = 10) = EpisodeSearcher(
            object : EpisodeRepository {
                override fun findVisibleTo(viewer: Viewer) = episodes
                override fun save(batch: EpisodeBatch) = error("search never saves episodes")
            },
            embeddings,
            PrepareEpisodeEmbedding(embeddings, object : EpisodeEmbeddingRepository {
                override fun find(key: EpisodeEmbeddingKey) = stored[key]
                override fun save(embedding: Embedding<EpisodeEmbeddingKey>) = stored.getOrPut(embedding.key) { embedding }
            }),
            limit,
        )
    }
}
