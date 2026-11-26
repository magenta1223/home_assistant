package com.homeassistant.application.port.inbound.sourceimport

import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId

/** Tells whom a user may let read the knowledge they submit. */
fun interface KnowledgeAudience {
    /** The members of the household of [userId], ordered by name; empty when [userId] is in none. */
    fun audienceOf(userId: UserId): List<RegisteredUser>

    companion object {
        val NONE = KnowledgeAudience { emptyList() }
    }
}
