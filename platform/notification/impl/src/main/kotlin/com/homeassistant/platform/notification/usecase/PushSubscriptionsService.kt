package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.sharedkernel.UserId

/** Keeps in [subscriptions] the browsers that receive notifications, subscribed with [sender]'s key. */
class PushSubscriptionsService(
    private val subscriptions: PushSubscriptionRepository,
    private val sender: PushSender,
) : PushSubscriptions {

    override fun applicationServerKey(): String = sender.applicationServerKey()

    override fun subscribe(subscription: PushSubscription): PushSubscription = subscriptions.save(subscription)

    override fun isSubscribed(owner: UserId): Boolean = subscriptions.findOf(owner).isNotEmpty()

    override fun unsubscribe(owner: UserId, endpoint: String) = subscriptions.delete(owner, endpoint)
}
