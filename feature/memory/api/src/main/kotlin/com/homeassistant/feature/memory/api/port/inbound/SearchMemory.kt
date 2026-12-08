package com.homeassistant.feature.memory.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Lets an agent look up stored memory while it answers a user. */
fun interface SearchMemory {
    /** The stored components and episodes [userId] can read that relate to [query], as a reference block. */
    fun search(userId: UserId, query: String): String
}
