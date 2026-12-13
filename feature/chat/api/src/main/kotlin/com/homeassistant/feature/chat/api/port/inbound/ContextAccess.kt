package com.homeassistant.feature.chat.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Tells the context tool server whose context a request may read, from the context token the agent presents. */
interface ContextAccess {
    /** The user [contextToken] was issued for, or null when it was never issued, was revoked or has expired. */
    fun ownerOf(contextToken: String): UserId?

    /** Whether [user] may read context now: only while they are in a household. */
    fun mayReadContext(user: UserId): Boolean
}
