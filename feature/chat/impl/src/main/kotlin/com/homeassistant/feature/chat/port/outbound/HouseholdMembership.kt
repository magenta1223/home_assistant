package com.homeassistant.feature.chat.port.outbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a user is in a household now, read when asked so a member who leaves loses access at once. */
fun interface HouseholdMembership {
    /** Whether [userId] is in a household now. */
    fun isInHousehold(userId: UserId): Boolean
}
