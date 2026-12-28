package com.homeassistant.platform.notification.api.port.inbound

import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.sharedkernel.UserId

/** Lets users have their browsers receive pushed notifications. */
interface PushSubscriptions {
    /** The application server key a browser subscribes with, Base64url-encoded as the Push API takes it. */
    fun applicationServerKey(): String

    /** Has notifications for [subscription]'s owner pushed to its browser too, and returns it. */
    fun subscribe(subscription: PushSubscription): PushSubscription

    /** Whether notifications for [owner] are pushed to any browser. */
    fun isSubscribed(owner: UserId): Boolean

    /** Stops pushing to the browser of [owner] at [endpoint]. */
    fun unsubscribe(owner: UserId, endpoint: String)
}
