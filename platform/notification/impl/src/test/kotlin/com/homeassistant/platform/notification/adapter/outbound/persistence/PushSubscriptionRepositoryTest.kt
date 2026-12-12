package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.notification.adapter.outbound.push.WebPushSender
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushSubscriptionRepositoryTest {
    @Test
    fun `a browser subscribing again replaces its subscription`() = withSubscriptions { subscriptions ->
        subscriptions.save(PHONE)
        subscriptions.save(PHONE.copy(auth = "renewed"))
        subscriptions.save(PushSubscription(OTHER, "https://push.example/other", "p256dh", "auth"))

        assertEquals(listOf(PHONE.copy(auth = "renewed")), subscriptions.findOf(OWNER))
    }

    @Test
    fun `a subscription is deleted only by its owner`() = withSubscriptions { subscriptions ->
        subscriptions.save(PHONE)

        subscriptions.delete(OTHER, PHONE.endpoint)
        assertEquals(listOf(PHONE), subscriptions.findOf(OWNER))

        subscriptions.delete(OWNER, PHONE.endpoint)
        assertTrue(subscriptions.findOf(OWNER).isEmpty())
    }

    @Test
    fun `the application server key stays the same across starts`() {
        val path = Files.createTempFile("push-keys", ".db")
        try {
            val first = serverKeyStoredIn(DatabaseFactory.init(path.toString()))

            assertEquals(first, serverKeyStoredIn(DatabaseFactory.init(path.toString())))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    /** The application server key a sender signing with the key pair kept in [db] hands to browsers. */
    private fun serverKeyStoredIn(db: SqliteDatabases): String =
        WebPushSender(AppConfig.WEB_PUSH_SUBJECT, WebPushKeyStore(db)).applicationServerKey()

    private fun withSubscriptions(test: (PushSubscriptionRepository) -> Unit) {
        val path = Files.createTempFile("push-subscriptions", ".db")
        try {
            test(PushSubscriptionRepositoryImpl(DatabaseFactory.init(path.toString())))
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
