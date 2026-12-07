package com.homeassistant.application.port.inbound.notification

import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.notification.PushSubscription

/** Lets users have their browsers receive pushed notifications. */
interface PushSubscriptions {
    /** The application server key a browser subscribes with, Base64url-encoded as the Push API takes it. */
    fun applicationServerKey(): String

    /** Has notifications for [subscription]'s owner pushed to its browser too, and returns it. */
    fun subscribe(subscription: PushSubscription): PushSubscription

    /** Stops pushing to the browser of [owner] at [endpoint]. */
    fun unsubscribe(owner: UserId, endpoint: String)
}
