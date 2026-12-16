package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import com.homeassistant.feature.memory.xmemory.adapter.inbound.NO_MATCH
import com.homeassistant.feature.memory.xmemory.adapter.inbound.memoryReference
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
            - [savedAt=1970-01-01T00:00:01Z] bought tea
            - [savedAt=1970-01-01T00:00:02Z] cake pickup
            """.trimIndent(),
            memoryReference(result),
        )
    }

    @Test
    fun `a search that finds nothing leaves out its section`() {
        val result = MemorySearchResult(emptyList(), listOf(FoundEpisode("cake pickup", 0L)))

        assertEquals("## Episodes\n- [savedAt=1970-01-01T00:00:00Z] cake pickup", memoryReference(result))
    }

    @Test
    fun `reference keeps whole lines within eight thousand characters and drops a title left alone`() {
        val long = "x".repeat(7_000)
        val result = MemorySearchResult(listOf(long), listOf(FoundEpisode("y".repeat(2_000), 0L)))

        assertEquals("## Components\n- $long", memoryReference(result))
    }

    @Test
    fun `a section whose first entry exceeds the budget leaves no match`() {
        assertEquals(NO_MATCH, memoryReference(MemorySearchResult(listOf("x".repeat(9_000)), emptyList())))
    }

    @Test
    fun `nothing found leaves no match`() {
        assertEquals(NO_MATCH, memoryReference(MemorySearchResult(emptyList(), emptyList())))
    }
}
