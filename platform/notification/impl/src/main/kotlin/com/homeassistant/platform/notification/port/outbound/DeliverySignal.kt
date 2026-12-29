package com.homeassistant.platform.notification.port.outbound

/** Tells whoever delivers the [NotificationOutbox] that notifications are waiting, without saying which. */
fun interface DeliverySignal {
    /** Has the outbox delivered as soon as the caller's transaction commits, or at once when there is none. */
    fun deliverAfterCommit()
}
