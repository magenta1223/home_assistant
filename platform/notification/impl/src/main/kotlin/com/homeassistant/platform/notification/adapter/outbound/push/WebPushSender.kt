package com.homeassistant.platform.notification.adapter.outbound.push

import com.homeassistant.platform.notification.adapter.outbound.persistence.WebPushKeyStore
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.PushResult
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.interaso.webpush.VapidKeys
import com.interaso.webpush.WebPush
import com.interaso.webpush.WebPushException
import com.interaso.webpush.WebPushService
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.Base64

/**
 * Pushes notifications with the Web Push protocol (RFC 8030), encrypted for each browser (RFC 8291) and signed with
 * [vapidKeys] (RFC 8292) on behalf of [subject], the contact URL or mailto address push services may reach.
 * Each is sent with high urgency, which asks for delivery even to a phone that is saving power.
 */
class WebPushSender internal constructor(subject: String, vapidKeys: VapidKeys) : PushSender {
    /** Signs with the key pair [keys] keeps, making and storing one on first use. */
    constructor(subject: String, keys: WebPushKeyStore) : this(subject, keys.findOrCreate())

    private val service = WebPushService(subject = subject, vapidKeys = vapidKeys)
    private val applicationServerKey = Base64.getUrlEncoder().withoutPadding().encodeToString(vapidKeys.applicationServerKey)

    override fun applicationServerKey(): String = applicationServerKey

    override fun send(subscription: PushSubscription, id: Long, notification: Notification): PushResult {
        val state = try {
            service.send(
                payload = Json.encodeToString(notification.toPayload(id)),
                endpoint = subscription.endpoint,
                p256dh = subscription.p256dh,
                auth = subscription.auth,
                ttl = TIME_TO_LIVE_SECONDS,
                urgency = WebPush.Urgency.High,
            )
        } catch (failure: WebPushException) {
            throw IllegalStateException("push service refused the notification: ${failure.message}", failure)
        } catch (failure: IOException) {
            throw IllegalStateException("push service unreachable: ${failure.message}", failure)
        }
        return when (state) {
            WebPush.SubscriptionState.ACTIVE -> PushResult.Accepted
            WebPush.SubscriptionState.EXPIRED -> PushResult.SubscriptionGone
        }
    }

    private fun Notification.toPayload(id: Long) = NotificationPayload(id, title, body, path)

    /** What the service worker reads from a push to show the notification. */
    @Serializable
    private data class NotificationPayload(val id: Long, val title: String, val body: String, val path: String)

    private companion object {
        /** How long a push service keeps a notification for a browser that is offline. */
        const val TIME_TO_LIVE_SECONDS = 24 * 60 * 60
    }
}
