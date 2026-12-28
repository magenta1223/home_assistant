package com.homeassistant.feature.todo.adapter.outbound.notification

import com.homeassistant.feature.todo.port.outbound.NotificationReach
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.sharedkernel.UserId

/** Asks [pushSubscriptions] whether a user has a browser that notifications are pushed to. */
class PushNotificationReach(private val pushSubscriptions: PushSubscriptions) : NotificationReach {
    override fun canReach(userId: UserId): Boolean = pushSubscriptions.isSubscribed(userId)
}
