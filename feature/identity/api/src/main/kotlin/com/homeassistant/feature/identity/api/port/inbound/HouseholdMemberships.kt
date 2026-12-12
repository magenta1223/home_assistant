package com.homeassistant.feature.identity.api.port.inbound

import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** Tells other features which household a user is in now and what their role there lets them do. */
interface HouseholdMemberships {
    /** The household [userId] is in now, or null when in none. */
    fun householdOf(userId: UserId): HouseholdId?

    /** Whether [userId] is in a household whose role for them grants [permission]. */
    fun isGranted(userId: UserId, permission: Permission): Boolean
}
