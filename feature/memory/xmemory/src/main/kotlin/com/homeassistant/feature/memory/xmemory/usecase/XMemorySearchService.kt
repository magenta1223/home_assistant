package com.homeassistant.feature.memory.xmemory.usecase

import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.port.outbound.household.HouseholdMembers
import com.homeassistant.feature.memory.xmemory.usecase.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.usecase.episode.EpisodeSearcher
import com.homeassistant.sharedkernel.UserId
import java.time.Instant

/**
 * Searches xMemory for a user and writes what it found as a reference: the statements of the matched Components, then
 * the nearest Episodes with the time each was saved. A search that finds nothing leaves out its section. Whole lines
 * are kept in that order up to [MAX_REFERENCE_CHARS], and a title is never left without an entry under it. The user
 * reads as a member of the household [householdMembers] tells they are in now.
 */
class XMemorySearchService(
    private val componentSearch: ComponentSearcher,
    private val episodeSearch: EpisodeSearcher,
    private val householdMembers: HouseholdMembers,
) : SearchMemory {
    override fun search(userId: UserId, query: String): String {
        val viewer = Viewer(userId, householdMembers.findHouseholdOf(userId))
        val lines = componentLines(componentSearch.search(viewer, query)) +
            episodeLines(episodeSearch.search(viewer, query))
        return withinBudget(lines).joinToString("\n").ifEmpty { NO_MATCH }
    }

    private fun componentLines(components: List<Component>): List<String> =
        section("Components", components.map { it.statement })

    private fun episodeLines(episodes: List<Episode>): List<String> =
        section("Episodes", episodes.map { "[savedAt=${Instant.ofEpochMilli(it.createdAt)}] ${it.content}" })

    private fun section(title: String, entries: List<String>): List<String> =
        if (entries.isEmpty()) emptyList() else listOf("$TITLE_MARK$title") + entries.map { "- $it" }

    /** The leading lines whose newline-joined length fits the budget, without a trailing title. */
    private fun withinBudget(lines: List<String>): List<String> {
        val joinedLengths = lines.runningFold(-1) { length, line -> length + 1 + line.length }.drop(1)
        return lines.take(joinedLengths.count { it <= MAX_REFERENCE_CHARS })
            .dropLastWhile { it.startsWith(TITLE_MARK) }
    }

    companion object {
        /** The reference returned when the user can read nothing that relates to the query. */
        const val NO_MATCH = "No stored memory matches this query."
        private const val MAX_REFERENCE_CHARS = 8_000
        private const val TITLE_MARK = "## "
    }
}
