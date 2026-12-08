package com.homeassistant.platform.notification.port.outbound

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription

/** Pushes notifications to browsers through their push services, signed with the application server key. */
interface PushSender {
    /** The application server key browsers subscribe with, Base64url-encoded. */
    fun applicationServerKey(): String

    /**
     * Pushes [notification] to the browser of [subscription].
     *
     * @throws IllegalStateException when the push service could not be reached or refused the message for a reason
     *   other than the subscription being gone.
     */
    fun send(subscription: PushSubscription, notification: Notification): PushResult
}

/** How a push service answered a pushed notification. */
sealed interface PushResult {
    /** The push service took the notification for delivery. */
    data object Accepted : PushResult

    /** The browser unsubscribed or the subscription expired, so nothing will ever reach it again. */
    data object SubscriptionGone : PushResult
}
