package com.homeassistant.application.port.inbound.sourceimport

import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId

/** Tells whom a user may let read the knowledge they submit. */
fun interface KnowledgeAudience {
    /** The members of the household of [userId], or [userId] alone when in none, ordered by name. */
    fun audienceOf(userId: UserId): List<RegisteredUser>

    companion object {
        val NONE = KnowledgeAudience { emptyList() }
    }
}
