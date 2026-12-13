package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.MemoryMcpTools
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MemoryMcpToolsTest {
    @Test
    fun `search_memory searches as the owner of the bearer context token`() = testApplication {
        val search = RecordingSearch()
        application { serveContextTools(OWNER, MemoryMcpTools(search)) }

        val result = callTool("search_memory", """{"query":"현관 비밀번호"}""")

        assertEquals(listOf(OWNER to "현관 비밀번호"), search.calls)
        assertEquals("reference for 현관 비밀번호", result.text())
        assertFalse(result.isToolError())
    }

    /** Answers every search with a reference naming the query. */
    private class RecordingSearch : SearchMemory {
        val calls = mutableListOf<Pair<UserId, String>>()

        override fun search(userId: UserId, query: String): String {
            calls += userId to query
            return "reference for $query"
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
    }
}
