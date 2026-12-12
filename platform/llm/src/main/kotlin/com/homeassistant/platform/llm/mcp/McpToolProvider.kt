package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server

/** MCP tools one module contributes to the context tool server. */
interface McpToolProvider {
    /** Registers this module's tools on [server], answering as [owner]. */
    fun register(server: Server, owner: UserId)
}
