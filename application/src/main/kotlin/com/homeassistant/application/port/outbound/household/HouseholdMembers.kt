package com.homeassistant.application.port.outbound.household

import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId

/** Tells who shares a household with a user, read when asked so a member who leaves stops sharing at once. */
interface HouseholdMembers {
    /** The members of the household of [userId], ordered by name; empty when [userId] is in none. */
    fun findMembersOf(userId: UserId): List<RegisteredUser>

    /**
     * The household of [userId] as access rules read it: its members, or [userId] alone when in none, ordered by name.
     * Empty only when [userId] is not a registered user.
     */
    fun findHouseholdIncluding(userId: UserId): List<RegisteredUser>
}
