package com.homeassistant.platform.notification.api.port.inbound

/** Pushes the notifications waiting to be delivered. */
fun interface DeliverNotifications {
    /** Pushes each waiting notification to every browser of its recipient, retrying later the ones that failed. */
    fun deliverWaiting()
}
