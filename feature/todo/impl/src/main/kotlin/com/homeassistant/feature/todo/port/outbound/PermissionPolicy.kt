package com.homeassistant.feature.todo.port.outbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a user's role in their household lets them manage every todo of the household. */
fun interface PermissionPolicy {
    /**
     * Whether [userId] is in a household whose role for them lets them change who can see, and delete, any todo of
     * the household, not only the ones they created.
     */
    fun canManageTodos(userId: UserId): Boolean
}
