package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.inbound.DeliverNotifications
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.PushResult
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import java.time.Clock
import java.time.Duration

/**
 * Pushes the notifications waiting in [outbox] with [sender] to every browser its recipient subscribed in
 * [subscriptions], forgetting browsers that are gone. A notification that fails is tried again later, waiting twice as
 * long each time, and given up after [MAX_ATTEMPTS] failures. It is delivered at least once: when one of a
 * recipient's browsers fails, the next try pushes to every browser again.
 */
class DeliverNotificationsService(
    private val outbox: NotificationOutbox,
    private val subscriptions: PushSubscriptionRepository,
    private val sender: PushSender,
    private val clock: Clock = Clock.systemUTC(),
) : DeliverNotifications {

    override fun deliverWaiting() {
        outbox.findWaiting(clock.instant(), BATCH_SIZE).forEach(::deliver)
    }

    private fun deliver(waiting: WaitingNotification) {
        try {
            subscriptions.findOf(waiting.notification.recipient).forEach { push(it, waiting) }
            outbox.remove(waiting.id)
        } catch (failure: IllegalStateException) {
            recordFailure(waiting, failure.message ?: failure.javaClass.name)
        }
    }

    private fun push(subscription: PushSubscription, waiting: WaitingNotification) {
        when (sender.send(subscription, waiting.id, waiting.notification)) {
            PushResult.Accepted -> Unit
            PushResult.SubscriptionGone -> subscriptions.delete(subscription.owner, subscription.endpoint)
        }
    }

    private fun recordFailure(waiting: WaitingNotification, error: String) {
        val failedAttempts = waiting.failedAttempts + 1
        if (failedAttempts >= MAX_ATTEMPTS) {
            outbox.markAbandoned(waiting.id, error)
        } else {
            outbox.markFailed(waiting.id, error, clock.instant() + FIRST_RETRY_DELAY.multipliedBy(1L shl (failedAttempts - 1)))
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val MAX_ATTEMPTS = 5
        val FIRST_RETRY_DELAY: Duration = Duration.ofMinutes(1)
    }
}
