package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository

/**
 * Ranks the episodes the requester can read by cosine to the question. Components hold only long-term knowledge, so
 * this is how a one-time event that left no Component is still found.
 */
class EpisodeSearcher(
    private val episodes: EpisodeRepository,
    private val queries: EmbeddingGenerator,
    private val embeddings: PrepareEpisodeEmbedding,
    private val limit: Int = DEFAULT_LIMIT,
) {
    init { require(limit > 0) { "limit must be positive" } }

    /** The episodes [viewer] can read nearest to [query], nearest first. */
    fun search(viewer: Viewer, query: String): List<Episode> {
        val readable = episodes.findVisibleTo(viewer).associateBy { it.id }
        if (readable.isEmpty()) return emptyList()
        val question = queries.embedQuery(query.trim())
        val vectors = readable.mapValues { (id, episode) -> embeddings.prepare(id, episode.content).vector }
        return EmbeddingGeometry
            .nearest(question, vectors, limit)
            .map { (id, _) -> readable.getValue(id) }
    }

    private companion object {
        /** xMemory retrieves 10 episodes beside its components. */
        const val DEFAULT_LIMIT = 10
    }
}