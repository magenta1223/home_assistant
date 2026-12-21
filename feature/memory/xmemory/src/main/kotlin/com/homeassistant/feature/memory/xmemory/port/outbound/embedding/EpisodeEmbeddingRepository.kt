package com.homeassistant.feature.memory.xmemory.port.outbound.embedding


interface EpisodeEmbeddingRepository {
    /** The stored embeddings of [keys], in one read; a key with no stored vector has none in the result. */
    fun findAll(keys: Collection<EpisodeEmbeddingKey>): List<Embedding<EpisodeEmbeddingKey>>

    /** Immutable per key. Concurrent preparation returns the first persisted vector. */
    fun save(embedding: Embedding<EpisodeEmbeddingKey>): Embedding<EpisodeEmbeddingKey>
}
