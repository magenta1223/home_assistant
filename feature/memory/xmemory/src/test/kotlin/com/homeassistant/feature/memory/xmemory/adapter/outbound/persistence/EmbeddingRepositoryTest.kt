package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmbeddingRepositoryTest {
    private val sources = TestSourceRecords()
    private val space = EmbeddingSpace("test", "passage:v1")
    private val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
    private val north = EmbeddingVector.normalized(listOf(0.0, 1.0))

    @Test
    fun `the stored Component embeddings of the given keys are found and a key with none is left out`() = withDatabase { db ->
        val repository = ComponentEmbeddingRepositoryImpl(db)
        val (first, second, unembedded) = ComponentRepositoryImpl(db)
            .save(EpisodeComponents(saveEpisode(db, "a").id, listOf("first", "second", "third")))
        val stored = listOf(Embedding(ComponentEmbeddingKey.of(first.id, first.statement, space), east),
            Embedding(ComponentEmbeddingKey.of(second.id, second.statement, space), north))
        stored.forEach(repository::save)

        val found = repository.findAll(stored.map { it.key } + ComponentEmbeddingKey.of(unembedded.id, unembedded.statement, space))

        assertEquals(stored.toSet(), found.toSet())
        assertTrue(repository.findAll(emptyList()).isEmpty())
    }

    @Test
    fun `the stored Episode embeddings of the given keys are found and a key with none is left out`() = withDatabase { db ->
        val repository = EpisodeEmbeddingRepositoryImpl(db)
        val (first, second, unembedded) = listOf("a", "b", "c").map { saveEpisode(db, it) }
        val stored = listOf(Embedding(EpisodeEmbeddingKey.of(first.id, first.content, space), east),
            Embedding(EpisodeEmbeddingKey.of(second.id, second.content, space), north))
        stored.forEach(repository::save)

        val found = repository.findAll(stored.map { it.key } + EpisodeEmbeddingKey.of(unembedded.id, unembedded.content, space))

        assertEquals(stored.toSet(), found.toSet())
        assertTrue(repository.findAll(emptyList()).isEmpty())
    }

    @Test
    fun `a stored vector is found with the coordinates it was saved with`() = withDatabase { db ->
        val repository = EpisodeEmbeddingRepositoryImpl(db)
        val episode = saveEpisode(db, "a")
        val vector = EmbeddingVector.normalized(listOf(0.1, -0.2, 0.3))
        val stored = Embedding(EpisodeEmbeddingKey.of(episode.id, episode.content, space), vector)
        repository.save(stored)

        assertEquals(listOf(stored), repository.findAll(listOf(stored.key)))
    }

    private fun saveEpisode(db: SqliteDatabases, name: String): Episode {
        val record = sources.store("source-$name", SUBMITTER, AccessControl.HOUSEHOLD, source = MemorySourceDescriptor("test", name))
        return EpisodeRepositoryImpl(db).save(EpisodeBatch(
            CREATOR,
            listOf(EpisodeProposal("title", "fact-$name", listOf(record.id))),
            sources.memoryRecordsOf(listOf(record.id)),
        )).single()
    }

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("embedding-store", ".db")
        try {
            block(DatabaseFactory.init(path.toString()))
        } finally {
            Files.deleteIfExists(path)
        }
    }
}

private val SUBMITTER = UserId("submitter")
private val CREATOR = UserId("creator")
