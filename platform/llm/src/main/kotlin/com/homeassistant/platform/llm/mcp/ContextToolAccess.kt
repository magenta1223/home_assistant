package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.UserId

/** Decides who is calling the context tools and whether they may. */
interface ContextToolAccess {
    /** The user [contextToken] was issued to, or null when it is unknown. */
    fun ownerOf(contextToken: String): UserId?

    /** Whether [user] may use the tools now. */
    fun mayUseTools(user: UserId): Boolean
}
