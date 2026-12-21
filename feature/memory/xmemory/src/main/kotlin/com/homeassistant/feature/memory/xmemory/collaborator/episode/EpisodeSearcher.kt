package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository

/**
 * Ranks the episodes the requester can read by cosine to the question. Components hold only long-term knowledge, so
 * this is how a one-time event that left no Component is still found.
 */
class EpisodeSearcher(
    private val episodes: EpisodeRepository,
    private val embeddings: PrepareEpisodeEmbedding,
    private val limit: Int = DEFAULT_LIMIT,
) {
    init { require(limit > 0) { "limit must be positive" } }

    /** The episodes [viewer] can read nearest to the embedded [question], nearest first. */
    fun search(viewer: Viewer, question: EmbeddingVector): List<Episode> {
        val readable = episodes.findVisibleTo(viewer).associateBy { it.id }
        if (readable.isEmpty()) return emptyList()
        val vectors = embeddings.prepareAll(readable.mapValues { it.value.content }).associate { it.key.episodeId to it.vector }
        return EmbeddingGeometry
            .nearest(question, vectors, limit)
            .map { (id, _) -> readable.getValue(id) }
    }

    private companion object {
        /** xMemory retrieves 10 episodes beside its components. */
        const val DEFAULT_LIMIT = 10
    }
}