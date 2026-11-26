package com.homeassistant.application.port.outbound.household

import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId

/** Tells who shares a household with a user, read when asked so a member who leaves stops sharing at once. */
interface HouseholdMembers {
    /** The members of the household of [userId], ordered by name; empty when [userId] is in none. */
    fun findMembersOf(userId: UserId): List<RegisteredUser>

    /** The household [userId] is in now, or null when in none. */
    fun findHouseholdOf(userId: UserId): HouseholdId?
}
