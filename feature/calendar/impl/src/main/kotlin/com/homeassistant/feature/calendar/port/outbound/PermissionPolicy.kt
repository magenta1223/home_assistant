package com.homeassistant.feature.calendar.port.outbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a user's role in their household lets them manage every event of the household. */
fun interface PermissionPolicy {
    /**
     * Whether [userId] is in a household whose role for them lets them change who can see, and delete, any event of
     * the household, not only the ones they created.
     */
    fun canManageEvents(userId: UserId): Boolean
}
