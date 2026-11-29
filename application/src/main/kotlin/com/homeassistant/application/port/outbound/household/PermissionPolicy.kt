package com.homeassistant.application.port.outbound.household

import com.homeassistant.domain.household.Permission
import com.homeassistant.domain.identity.UserId

/** Tells whether a user's role in their household grants a permission. */
fun interface PermissionPolicy {
    /** Whether [userId] is in a household whose role for them grants [permission]. */
    fun isGranted(userId: UserId, permission: Permission): Boolean
}
