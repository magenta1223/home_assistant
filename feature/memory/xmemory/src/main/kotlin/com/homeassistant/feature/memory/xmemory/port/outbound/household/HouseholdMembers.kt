package com.homeassistant.feature.memory.xmemory.port.outbound.household

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** Tells which household a user is in, read when asked so a member who leaves stops reading its memory at once. */
fun interface HouseholdMembers {
    /** The household [userId] is in now, or null when in none. */
    fun findHouseholdOf(userId: UserId): HouseholdId?
}
