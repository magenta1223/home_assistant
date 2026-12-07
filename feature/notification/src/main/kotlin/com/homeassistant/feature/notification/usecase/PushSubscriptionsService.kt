package com.homeassistant.feature.notification.usecase

import com.homeassistant.application.port.inbound.notification.PushSubscriptions
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.notification.PushSubscription
import com.homeassistant.feature.notification.port.outbound.PushSender
import com.homeassistant.feature.notification.port.outbound.PushSubscriptionRepository

/** Keeps in [subscriptions] the browsers that receive notifications, subscribed with [sender]'s key. */
class PushSubscriptionsService(
    private val subscriptions: PushSubscriptionRepository,
    private val sender: PushSender,
) : PushSubscriptions {

    override fun applicationServerKey(): String = sender.applicationServerKey()

    override fun subscribe(subscription: PushSubscription): PushSubscription = subscriptions.save(subscription)

    override fun unsubscribe(owner: UserId, endpoint: String) = subscriptions.delete(owner, endpoint)
}
