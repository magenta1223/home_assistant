package com.homeassistant.feature.identity.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a user belongs to a household, which every feature except signing in and joining one requires. */
fun interface HouseholdMembershipCheck {
    /** Returns whether [userId] is a member of a household now. */
    fun isInHousehold(userId: UserId): Boolean
}
