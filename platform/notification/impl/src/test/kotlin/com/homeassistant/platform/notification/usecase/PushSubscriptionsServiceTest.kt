package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.PushResult
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushSubscriptionsServiceTest {
    @Test
    fun `only someone with a browser of their own is subscribed`() {
        val service = PushSubscriptionsService(OnePhone, UnusedSender)

        assertTrue(service.isSubscribed(OWNER))
        assertFalse(service.isSubscribed(OTHER))
    }

    /** The one phone [OWNER] subscribed. */
    private object OnePhone : PushSubscriptionRepository {
        private val phone = PushSubscription(OWNER, "https://push.example/phone", "p256dh", "auth")

        override fun findOf(owner: UserId): List<PushSubscription> = listOf(phone).filter { it.owner == owner }

        override fun save(subscription: PushSubscription): PushSubscription = error("unused")
        override fun delete(owner: UserId, endpoint: String) = error("unused")
    }

    private object UnusedSender : PushSender {
        override fun applicationServerKey(): String = error("unused")
        override fun send(subscription: PushSubscription, id: Long, notification: Notification): PushResult =
            error("unused")
    }

    private companion object {
        val OWNER = UserId("donghoon")
        val OTHER = UserId("seungmin")
    }
}
