package com.homeassistant.platform.notification.adapter.inbound.scheduler

import com.homeassistant.platform.notification.port.inbound.DeliverNotifications
import com.homeassistant.platform.runtime.ScheduledWorker

/**
 * Runs [DeliverNotifications] when asked to run soon, and every [intervalSeconds] for those to be tried again after a
 * failure or left from before a restart.
 */
class NotificationDeliveryWorker(
    private val deliverNotifications: DeliverNotifications,
    intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
) : ScheduledWorker("notification-delivery", intervalSeconds) {
    override fun execute() {
        deliverNotifications.deliverWaiting()
    }

    private companion object {
        const val DEFAULT_INTERVAL_SECONDS = 15L
    }
}
