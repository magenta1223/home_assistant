package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.PushResult
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeliverNotificationsServiceTest {
    private val outbox = InMemoryOutbox()
    private val subscriptions = InMemorySubscriptions()
    private val sender = ScriptedSender()
    private val service = DeliverNotificationsService(outbox, subscriptions, sender, Clock.fixed(NOW, ZoneOffset.UTC))

    @Test
    fun `a waiting notification is pushed to every browser of its recipient and then delivered`() {
        subscriptions.save(PHONE)
        subscriptions.save(LAPTOP)
        outbox.add(ASSIGNED)

        service.deliverWaiting()

        assertEquals(listOf(Triple(PHONE, 1L, ASSIGNED), Triple(LAPTOP, 1L, ASSIGNED)), sender.sent)
        assertEquals(setOf(1L), outbox.delivered)
    }

    @Test
    fun `a browser that is gone is forgotten`() {
        subscriptions.save(PHONE)
        sender.gone += PHONE.endpoint
        outbox.add(ASSIGNED)

        service.deliverWaiting()

        assertTrue(subscriptions.findOf(OWNER).isEmpty())
        assertEquals(setOf(1L), outbox.delivered)
    }

    @Test
    fun `a failed push is retried later, waiting longer each time, and given up after the fifth failure`() {
        subscriptions.save(PHONE)
        sender.failing = true
        outbox.add(ASSIGNED)

        service.deliverWaiting()
        assertEquals(NOW.plusSeconds(60), outbox.retryAt[1L])

        outbox.failedAttempts[1L] = 3
        service.deliverWaiting()
        assertEquals(NOW.plusSeconds(60 * 8), outbox.retryAt[1L])

        outbox.failedAttempts[1L] = 4
        service.deliverWaiting()
        assertEquals(setOf(1L), outbox.abandoned)
    }

    /** Keeps notifications by id; every waiting one is due. */
    private class InMemoryOutbox : NotificationOutbox {
        private val notifications = linkedMapOf<Long, Notification>()
        val failedAttempts = mutableMapOf<Long, Int>()
        val retryAt = mutableMapOf<Long, Instant>()
        val delivered = mutableSetOf<Long>()
        val abandoned = mutableSetOf<Long>()

        fun add(notification: Notification) = add(listOf(notification), Instant.EPOCH)

        override fun add(notifications: List<Notification>, now: Instant) {
            notifications.forEach { this.notifications[this.notifications.size + 1L] = it }
        }

        override fun findWaiting(now: Instant, limit: Int): List<WaitingNotification> =
            notifications.filterKeys { it !in delivered && it !in abandoned }
                .map { (id, notification) -> WaitingNotification(id, notification, failedAttempts[id] ?: 0) }
                .take(limit)

        override fun remove(id: Long) {
            delivered += id
        }

        override fun markFailed(id: Long, error: String, retryAt: Instant) {
            failedAttempts[id] = (failedAttempts[id] ?: 0) + 1
            this.retryAt[id] = retryAt
        }

        override fun markAbandoned(id: Long, error: String) {
            abandoned += id
        }
    }

    private class InMemorySubscriptions : PushSubscriptionRepository {
        private val stored = linkedMapOf<String, PushSubscription>()

        override fun findOf(owner: UserId): List<PushSubscription> = stored.values.filter { it.owner == owner }

        override fun save(subscription: PushSubscription): PushSubscription {
            stored[subscription.endpoint] = subscription
            return subscription
        }

        override fun delete(owner: UserId, endpoint: String) {
            stored.remove(endpoint)
        }
    }

    /** Accepts every push except to the endpoints in [gone], or fails every push while [failing]. */
    private class ScriptedSender : PushSender {
        val sent = mutableListOf<Triple<PushSubscription, Long, Notification>>()
        val gone = mutableSetOf<String>()
        var failing = false

        override fun applicationServerKey(): String = "key"

        override fun send(subscription: PushSubscription, id: Long, notification: Notification): PushResult {
            check(!failing) { "push service unreachable" }
            sent += Triple(subscription, id, notification)
            return if (subscription.endpoint in gone) PushResult.SubscriptionGone else PushResult.Accepted
        }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-07T10:00:00Z")
        val OWNER = UserId("donghoon")
        val PHONE = PushSubscription(OWNER, "https://push.example/phone", "p256dh", "auth")
        val LAPTOP = PushSubscription(OWNER, "https://push.example/laptop", "p256dh", "auth")
        val ASSIGNED = Notification(OWNER, "할 일이 맡겨졌어요", "분리수거", "/todo?id=todo-1")
    }
}
