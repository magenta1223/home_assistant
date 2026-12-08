package com.homeassistant.adapter.inbound.scheduler

import com.homeassistant.platform.notification.api.port.inbound.DeliverNotifications

/** Runs [DeliverNotifications] every [intervalSeconds]. */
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
