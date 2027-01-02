package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The reference written when the user can read nothing that relates to the query. */
internal const val NO_MATCH = "No stored memory matches this query."

private const val MAX_REFERENCE_CHARS = 8_000
private const val TITLE_MARK = "## "

/**
 * agent가 읽을 참고 자료로 쓴 [result]. Component statement 다음에 Episode를 쓰고, Episode마다 저장된 시각을 [zone]의
 * 시각으로 붙인다. 찾은 것이 없는 쪽은 section을 뺀다. 줄은 이 순서대로 [MAX_REFERENCE_CHARS]까지 통째로만 담고,
 * 아래에 entry가 없는 title은 남기지 않는다.
 */
internal fun memoryReference(result: MemorySearchResult, zone: ZoneId): String {
    val episodeLines = result.episodes.map { episodeLine(it, zone) }
    val lines = section("Components", result.statements) + section("Episodes", episodeLines)
    return withinBudget(lines).joinToString("\n").ifEmpty { NO_MATCH }
}

private fun episodeLine(episode: FoundEpisode, zone: ZoneId): String {
    val savedAt = Instant.ofEpochMilli(episode.savedAt).atZone(zone)
    return "[savedAt=${savedAt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)}] ${episode.content}"
}

private fun section(title: String, entries: List<String>): List<String> =
    if (entries.isEmpty()) emptyList() else listOf("$TITLE_MARK$title") + entries.map { "- $it" }

/** The leading lines whose newline-joined length fits the budget, without a trailing title. */
private fun withinBudget(lines: List<String>): List<String> {
    val joinedLengths = lines.runningFold(-1) { length, line -> length + 1 + line.length }.drop(1)
    return lines.take(joinedLengths.count { it <= MAX_REFERENCE_CHARS })
        .dropLastWhile { it.startsWith(TITLE_MARK) }
}
