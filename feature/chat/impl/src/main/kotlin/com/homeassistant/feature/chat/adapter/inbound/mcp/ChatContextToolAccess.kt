package com.homeassistant.feature.chat.adapter.inbound.mcp

import com.homeassistant.feature.chat.api.port.inbound.ContextAccess
import com.homeassistant.platform.llm.mcp.ContextToolAccess
import com.homeassistant.sharedkernel.UserId

/**
 * Lets the context tools answer as the user a chat turn's context token was issued to, while [contextAccess] lets that
 * user read context.
 */
class ChatContextToolAccess(private val contextAccess: ContextAccess) : ContextToolAccess {
    override fun ownerOf(contextToken: String): UserId? = contextAccess.ownerOf(contextToken)

    override fun mayUseTools(user: UserId): Boolean = contextAccess.mayReadContext(user)
}
