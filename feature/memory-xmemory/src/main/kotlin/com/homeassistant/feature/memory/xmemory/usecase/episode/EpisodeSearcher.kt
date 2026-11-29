package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.application.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareEpisodeEmbedding
import com.homeassistant.domain.embedding.EmbeddingGeometry
import com.homeassistant.domain.memory.xmemory.episode.Episode
import com.homeassistant.application.port.inbound.identity.UserAccessDeniedException
import com.homeassistant.application.port.outbound.identity.UserAccessPolicy
import com.homeassistant.domain.identity.UserId

/**
 * Ranks the episodes the requester can read by cosine to the question. Components hold only long-term knowledge, so
 * this is how a one-time event that left no Component is still found.
 */
class EpisodeSearcher(
    private val episodes: EpisodeRepository,
    private val queries: EmbeddingGenerator,
    private val embeddings: PrepareEpisodeEmbedding,
    private val accessPolicy: UserAccessPolicy,
    private val limit: Int = DEFAULT_LIMIT,
) {
    init { require(limit > 0) { "limit must be positive" } }

    fun search(userId: UserId, query: String): List<Episode> {
        if (!accessPolicy.isAuthorized(userId)) throw UserAccessDeniedException()
        val readable = episodes.findVisibleTo(userId).associateBy { it.id }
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