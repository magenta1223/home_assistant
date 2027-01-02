package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.FoundEpisode
import com.homeassistant.feature.memory.api.port.inbound.MemorySearchResult
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MemoryMcpToolsTest {
    @Test
    fun `search_memory searches as the owner of the bearer context token`() = testApplication {
        val search = RecordingSearch()
        application { serveContextTools(OWNER, MemoryMcpTools(search, ZoneId.of("Asia/Seoul"))) }

        val result = callTool("search_memory", """{"query":"현관 비밀번호"}""")

        assertEquals(listOf(OWNER to "현관 비밀번호"), search.calls)
        assertEquals(
            """
            ## Components
            - 현관 비밀번호 is 1234
            ## Episodes
            - [savedAt=1970-01-01T09:00:01+09:00] 현관 비밀번호 바꿈
            """.trimIndent(),
            result.text(),
        )
        assertFalse(result.isToolError())
    }

    /** Answers every search with a statement and an Episode naming the query. */
    private class RecordingSearch : SearchMemory {
        val calls = mutableListOf<Pair<UserId, String>>()

        override fun search(userId: UserId, query: String): MemorySearchResult {
            calls += userId to query
            return MemorySearchResult(listOf("$query is 1234"), listOf(FoundEpisode("$query 바꿈", 1_000)))
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
    }
}
