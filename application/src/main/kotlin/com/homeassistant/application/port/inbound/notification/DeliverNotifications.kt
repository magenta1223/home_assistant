package com.homeassistant.application.port.inbound.notification

/** Pushes the notifications waiting to be delivered. */
fun interface DeliverNotifications {
    /** Pushes each waiting notification to every browser of its recipient, retrying later the ones that failed. */
    fun deliverWaiting()
}
