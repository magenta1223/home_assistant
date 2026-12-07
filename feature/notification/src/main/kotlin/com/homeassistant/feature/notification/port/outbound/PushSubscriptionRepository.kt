package com.homeassistant.feature.notification.port.outbound

import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.notification.PushSubscription

/** Stores the browsers each user has notifications pushed to, one per endpoint. */
interface PushSubscriptionRepository {
    /** The browsers [owner] subscribed. */
    fun findOf(owner: UserId): List<PushSubscription>

    /** Stores [subscription], replacing the one stored for its endpoint, and returns it. */
    fun save(subscription: PushSubscription): PushSubscription

    /** Deletes the subscription of [owner] at [endpoint], if there is one. */
    fun delete(owner: UserId, endpoint: String)
}
