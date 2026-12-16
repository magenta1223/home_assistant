package com.homeassistant.feature.memory.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Lets an agent look up stored memory while it answers a user. */
fun interface SearchMemory {
    /** The stored components and episodes [userId] can read that relate to [query]. */
    fun search(userId: UserId, query: String): MemorySearchResult
}

/** The [statements] of the matched components and the nearest [episodes], each nearest first. */
data class MemorySearchResult(
    val statements: List<String>,
    val episodes: List<FoundEpisode>,
)

/** An episode's [content] and when it was saved, [savedAt] in epoch milliseconds. */
data class FoundEpisode(
    val content: String,
    val savedAt: Long,
)
