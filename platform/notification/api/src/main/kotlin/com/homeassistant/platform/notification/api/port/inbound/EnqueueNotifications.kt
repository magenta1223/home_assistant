package com.homeassistant.platform.notification.api.port.inbound

import com.homeassistant.platform.notification.api.domain.Notification

/** Leaves notifications to be pushed. */
fun interface EnqueueNotifications {
    /**
     * Leaves [notifications] waiting to be pushed at once. Called inside the transaction of the change they tell about,
     * they are kept exactly when that change is.
     */
    fun enqueue(notifications: List<Notification>)
}
