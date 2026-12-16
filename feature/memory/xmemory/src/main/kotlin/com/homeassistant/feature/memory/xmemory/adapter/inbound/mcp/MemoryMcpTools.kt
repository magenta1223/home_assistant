package com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp

import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.platform.llm.mcp.McpToolProvider
import com.homeassistant.platform.llm.mcp.string
import com.homeassistant.platform.llm.mcp.stringArgument
import com.homeassistant.platform.llm.mcp.textResult
import com.homeassistant.platform.llm.mcp.toolError
import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject

/** The tool with which an agent searches the household's stored memory with [searchMemory]. */
class MemoryMcpTools(private val searchMemory: SearchMemory) : McpToolProvider {
    /** Registers search_memory on [server], searching the memory [owner] may read as [owner]. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addTool(
            name = SEARCH_MEMORY,
            description = "Searches the household's stored memory (long-term facts and saved episodes) the user " +
                "may read. Returns matching facts and episodes with the time each episode was saved.",
            inputSchema = ToolSchema(
                properties = buildJsonObject { string(QUERY, "What to look for, in the user's language.") },
                required = listOf(QUERY),
            ),
        ) { request ->
            val query = request.stringArgument(QUERY)
                ?: return@addTool toolError("$QUERY is required")
            textResult { memoryReference(searchMemory.search(owner, query)) }
        }
    }
}

private const val SEARCH_MEMORY = "search_memory"
private const val QUERY = "query"
