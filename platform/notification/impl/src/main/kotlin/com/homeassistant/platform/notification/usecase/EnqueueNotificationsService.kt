package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import java.time.Clock

/** Leaves notifications in [outbox], due at once by [clock]. */
class EnqueueNotificationsService(
    private val outbox: NotificationOutbox,
    private val clock: Clock = Clock.systemUTC(),
) : EnqueueNotifications {
    override fun enqueue(notifications: List<Notification>) {
        outbox.add(notifications, clock.instant())
    }
}
