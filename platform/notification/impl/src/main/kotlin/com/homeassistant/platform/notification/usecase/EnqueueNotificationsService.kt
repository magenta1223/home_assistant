package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.notification.port.outbound.DeliverySignal
import com.homeassistant.platform.notification.port.outbound.NotificationChangeSignal
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import java.time.Clock

/**
 * 알림을 [clock]의 현재 시각에 바로 발송하도록 [outbox]에 넣고, [delivery]로 발송을 요청하고, [changes]로 받는 사람의
 * 열려 있는 화면에 알린다.
 */
class EnqueueNotificationsService(
    private val outbox: NotificationOutbox,
    private val delivery: DeliverySignal,
    private val changes: NotificationChangeSignal,
    private val clock: Clock = Clock.systemUTC(),
) : EnqueueNotifications {
    override fun enqueue(notifications: List<Notification>) {
        outbox.add(notifications, clock.instant())
        delivery.deliverAfterCommit()
        changes.tellAfterCommit(notifications.map { it.recipient }.toSet())
    }
}
