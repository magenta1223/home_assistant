package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import java.time.Instant

/** The reference written when the user can read nothing that relates to the query. */
internal const val NO_MATCH = "No stored memory matches this query."

private const val MAX_REFERENCE_CHARS = 8_000
private const val TITLE_MARK = "## "

/**
 * [result] written for the agent as a reference: the Component statements, then the Episodes with the time each was
 * saved. A search that found nothing leaves out its section. Whole lines are kept in that order up to
 * [MAX_REFERENCE_CHARS], and a title is never left without an entry under it.
 */
internal fun memoryReference(result: MemorySearchResult): String {
    val lines = section("Components", result.statements) + section("Episodes", result.episodes.map(::episodeLine))
    return withinBudget(lines).joinToString("\n").ifEmpty { NO_MATCH }
}

private fun episodeLine(episode: FoundEpisode): String = "[savedAt=${Instant.ofEpochMilli(episode.savedAt)}] ${episode.content}"

private fun section(title: String, entries: List<String>): List<String> =
    if (entries.isEmpty()) emptyList() else listOf("$TITLE_MARK$title") + entries.map { "- $it" }

/** The leading lines whose newline-joined length fits the budget, without a trailing title. */
private fun withinBudget(lines: List<String>): List<String> {
    val joinedLengths = lines.runningFold(-1) { length, line -> length + 1 + line.length }.drop(1)
    return lines.take(joinedLengths.count { it <= MAX_REFERENCE_CHARS })
        .dropLastWhile { it.startsWith(TITLE_MARK) }
}
