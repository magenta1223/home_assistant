package com.homeassistant.feature.finance.port.outbound

import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Tells who shares a household with a user, read when asked so a member who leaves stops sharing at once. */
fun interface HouseholdMembers {
    /** The members of the household of [userId], ordered by name; empty when [userId] is in none. */
    fun findMembersOf(userId: UserId): List<RegisteredUser>
}
