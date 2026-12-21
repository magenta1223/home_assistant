package com.homeassistant.feature.memory.xmemory.usecase

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.xmemory.collaborator.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.collaborator.episode.EpisodeSearcher
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.household.HouseholdMembers
import com.homeassistant.sharedkernel.UserId

/**
 * Searches xMemory for a user: the statements of the matched Components and the nearest Episodes with the time each
 * was saved. The question is embedded once by [queries] for both searches. The user reads as a member of the household
 * [householdMembers] tells they are in now.
 */
class XMemorySearchService(
    private val componentSearch: ComponentSearcher,
    private val episodeSearch: EpisodeSearcher,
    private val queries: EmbeddingGenerator,
    private val householdMembers: HouseholdMembers,
) : SearchMemory {
    override fun search(userId: UserId, query: String): MemorySearchResult {
        val viewer = Viewer(userId, householdMembers.findHouseholdOf(userId))
        val question = queries.embedQuery(query.trim())
        return MemorySearchResult(
            statements = componentSearch.search(viewer, question).map { it.statement },
            episodes = episodeSearch.search(viewer, question).map { FoundEpisode(it.content, it.createdAt) },
        )
    }
}
