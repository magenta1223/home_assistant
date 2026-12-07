package com.homeassistant.feature.sourceimport.port.outbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a user's role in their household lets them see how the household's imports are going. */
fun interface PermissionPolicy {
    /** Whether [userId] is in a household whose role for them lets them see the import status of its members. */
    fun canViewImportStatus(userId: UserId): Boolean
}
