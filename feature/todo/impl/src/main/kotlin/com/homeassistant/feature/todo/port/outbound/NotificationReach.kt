package com.homeassistant.feature.todo.port.outbound

import com.homeassistant.sharedkernel.UserId

/** Tells whether a notification would reach a user. */
fun interface NotificationReach {
    /** Whether [userId] has a device that receives notifications. */
    fun canReach(userId: UserId): Boolean
}
