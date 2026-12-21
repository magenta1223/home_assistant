package com.homeassistant.feature.memory.xmemory.port.outbound.embedding


interface ComponentEmbeddingRepository {
    /** The stored embeddings of [keys], in one read; a key with no stored vector has none in the result. */
    fun findAll(keys: Collection<ComponentEmbeddingKey>): List<Embedding<ComponentEmbeddingKey>>

    /** Immutable per key. Concurrent preparation returns the first persisted vector. */
    fun save(embedding: Embedding<ComponentEmbeddingKey>): Embedding<ComponentEmbeddingKey>
}
