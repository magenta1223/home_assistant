package com.homeassistant.adapter.outbound.persistence.repo.notification

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushSubscriptionRepositoryTest {
    @Test
    fun `a browser subscribing again replaces its subscription`() = withStores { stores ->
        stores.pushSubscriptions.save(PHONE)
        stores.pushSubscriptions.save(PHONE.copy(auth = "renewed"))
        stores.pushSubscriptions.save(PushSubscription(OTHER, "https://push.example/other", "p256dh", "auth"))

        assertEquals(listOf(PHONE.copy(auth = "renewed")), stores.pushSubscriptions.findOf(OWNER))
    }

    @Test
    fun `a subscription is deleted only by its owner`() = withStores { stores ->
        stores.pushSubscriptions.save(PHONE)

        stores.pushSubscriptions.delete(OTHER, PHONE.endpoint)
        assertEquals(listOf(PHONE), stores.pushSubscriptions.findOf(OWNER))

        stores.pushSubscriptions.delete(OWNER, PHONE.endpoint)
        assertTrue(stores.pushSubscriptions.findOf(OWNER).isEmpty())
    }

    @Test
    fun `the application server key stays the same across starts`() {
        val path = Files.createTempFile("push-keys", ".db")
        try {
            val first = RepositoryFactory.create(DatabaseFactory.init(path.toString())).pushSender.applicationServerKey()

            assertEquals(first, RepositoryFactory.create(DatabaseFactory.init(path.toString())).pushSender.applicationServerKey())
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("push-subscriptions", ".db")
        try {
            test(RepositoryFactory.create(DatabaseFactory.init(path.toString())))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val OWNER = UserId("donghoon")
        val OTHER = UserId("seungmin")
        val PHONE = PushSubscription(OWNER, "https://push.example/phone", "p256dh", "auth")
    }
}
