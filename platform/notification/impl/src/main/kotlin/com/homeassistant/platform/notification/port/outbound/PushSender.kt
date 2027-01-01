package com.homeassistant.platform.notification.port.outbound

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription

/** Pushes notifications to browsers through their push services, signed with the application server key. */
interface PushSender {
    /** The application server key browsers subscribe with, Base64url-encoded. */
    fun applicationServerKey(): String

    /**
     * [id]로 보관하는 [notification]을 [subscription]의 브라우저로 보낸다. 브라우저는 이 id로 자신이 띄운 알림을 구분한다.
     *
     * @throws IllegalStateException push 서비스에 연결하지 못했거나, 구독이 없어진 것 외의 이유로 거절됐을 때.
     */
    fun send(subscription: PushSubscription, id: Long, notification: Notification): PushResult
}

/** How a push service answered a pushed notification. */
sealed interface PushResult {
    /** The push service took the notification for delivery. */
    data object Accepted : PushResult

    /** The browser unsubscribed or the subscription expired, so nothing will ever reach it again. */
    data object SubscriptionGone : PushResult
}
