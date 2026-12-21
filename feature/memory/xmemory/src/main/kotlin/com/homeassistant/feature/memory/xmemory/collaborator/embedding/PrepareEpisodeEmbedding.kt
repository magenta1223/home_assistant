package com.homeassistant.feature.memory.xmemory.collaborator.embedding

import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository

/** Provides an episode's vector for Component placement, generating and storing it only when its content is not stored yet. */
class PrepareEpisodeEmbedding(
    private val generator: EmbeddingGenerator,
    private val store: EpisodeEmbeddingRepository,
) {
    /** The model and input format every prepared vector belongs to. */
    val space: EmbeddingSpace get() = generator.space

    /** True when the embedding generator can be called now. */
    fun isAvailable(): Boolean = generator.isAvailable()

    /** The stored vector of an episode's [content] in [space], generated and stored first when missing. */
    fun prepare(episodeId: Int, content: String): Embedding<EpisodeEmbeddingKey> = prepareAll(mapOf(episodeId to content)).single()

    /**
     * The stored vectors of the episodes' contents, given by episode id, in [space] and in their order. The stored ones are
     * read in one lookup, and only the missing ones are generated and stored.
     */
    fun prepareAll(contentsByEpisodeId: Map<Int, String>): List<Embedding<EpisodeEmbeddingKey>> {
        val contents = contentsByEpisodeId.entries.associate { (id, content) -> EpisodeEmbeddingKey.of(id, content, space) to content }
        val stored = store.findAll(contents.keys).associateBy { it.key }
        return contents.map { (key, content) -> stored[key] ?: store.save(Embedding(key, generator.embedDocument(content))) }
    }
}
