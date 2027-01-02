package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class MemoryReferenceTest {
    @Test
    fun `component statements come before the episodes with their saved time`() {
        val result = MemorySearchResult(
            statements = listOf("likes tea", "walks the dog daily"),
            episodes = listOf(FoundEpisode("bought tea", 1_000L), FoundEpisode("cake pickup", 2_000L)),
        )

        assertEquals(
            """
            ## Components
            - likes tea
            - walks the dog daily
            ## Episodes
            - [savedAt=1970-01-01T09:00:01+09:00] bought tea
            - [savedAt=1970-01-01T09:00:02+09:00] cake pickup
            """.trimIndent(),
            memoryReference(result, HOUSEHOLD_ZONE),
        )
    }

    @Test
    fun `an episode saved late in the UTC day carries the day and time the household saw when it was saved`() {
        val savedAt = Instant.parse("2027-01-01T22:42:00Z").toEpochMilli()
        val result = MemorySearchResult(emptyList(), listOf(FoundEpisode("cake pickup", savedAt)))

        assertEquals(
            "## Episodes\n- [savedAt=2027-01-02T07:42:00+09:00] cake pickup",
            memoryReference(result, HOUSEHOLD_ZONE),
        )
    }

    @Test
    fun `a search that finds nothing leaves out its section`() {
        val result = MemorySearchResult(emptyList(), listOf(FoundEpisode("cake pickup", 0L)))

        assertEquals(
            "## Episodes\n- [savedAt=1970-01-01T09:00:00+09:00] cake pickup",
            memoryReference(result, HOUSEHOLD_ZONE),
        )
    }

    @Test
    fun `reference keeps whole lines within eight thousand characters and drops a title left alone`() {
        val long = "x".repeat(7_000)
        val result = MemorySearchResult(listOf(long), listOf(FoundEpisode("y".repeat(2_000), 0L)))

        assertEquals("## Components\n- $long", memoryReference(result, HOUSEHOLD_ZONE))
    }

    @Test
    fun `a section whose first entry exceeds the budget leaves no match`() {
        val result = MemorySearchResult(listOf("x".repeat(9_000)), emptyList())

        assertEquals(NO_MATCH, memoryReference(result, HOUSEHOLD_ZONE))
    }

    @Test
    fun `nothing found leaves no match`() {
        assertEquals(NO_MATCH, memoryReference(MemorySearchResult(emptyList(), emptyList()), HOUSEHOLD_ZONE))
    }

    private companion object {
        val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
