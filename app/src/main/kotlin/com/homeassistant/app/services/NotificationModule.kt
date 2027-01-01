package com.homeassistant.app.services

import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.notification.adapter.inbound.scheduler.NotificationDeliveryWorker
import com.homeassistant.platform.notification.adapter.outbound.liveupdate.LiveNotificationChangeSignal
import com.homeassistant.platform.notification.adapter.outbound.persistence.NotificationOutboxRepository
import com.homeassistant.platform.notification.adapter.outbound.persistence.NotificationRepositoryImpl
import com.homeassistant.platform.notification.adapter.outbound.persistence.PushSubscriptionRepositoryImpl
import com.homeassistant.platform.notification.adapter.outbound.persistence.WebPushKeyStore
import com.homeassistant.platform.notification.adapter.outbound.push.WebPushSender
import com.homeassistant.platform.notification.usecase.DeliverNotificationsService
import com.homeassistant.platform.notification.usecase.EnqueueNotificationsService
import com.homeassistant.platform.notification.usecase.NotificationCenterService
import com.homeassistant.platform.notification.usecase.PushSubscriptionsService
import com.homeassistant.platform.persistence.SqliteDatabases

/**
 * [db] 위에 알림을 조립한다. 받은 알림을 보여 주는 알림함, 알림을 받는 브라우저, [webPushSubject]로 서명해 발송하는
 * worker로 이루어지며, 바뀐 것은 [publishLiveUpdate]로 열려 있는 화면에 알린다.
 */
internal class NotificationModule(
    db: SqliteDatabases,
    webPushSubject: String,
    publishLiveUpdate: PublishLiveUpdate,
) {
    private val subscriptions = PushSubscriptionRepositoryImpl(db)
    private val outbox = NotificationOutboxRepository(db)
    private val notificationChanges = LiveNotificationChangeSignal(db, publishLiveUpdate)

    /** Pushes notifications, signed with the key pair kept in [db]. */
    private val pushSender = WebPushSender(webPushSubject, WebPushKeyStore(db))

    /** Keeps the browsers each user has notifications pushed to. */
    val pushSubscriptions = PushSubscriptionsService(subscriptions, pushSender)

    /** 사용자별로 받은 알림과 그 확인 상태. */
    val center = NotificationCenterService(NotificationRepositoryImpl(db), notificationChanges)

    private val deliveryWorker =
        NotificationDeliveryWorker(DeliverNotificationsService(outbox, subscriptions, pushSender))

    /**
     * 다른 기능이 보내는 알림을 그 변경과 같은 transaction에서 outbox에 넣고, commit되면 발송 worker를 깨우고 받는
     * 사람의 열려 있는 화면에 알린다.
     */
    val enqueueNotifications =
        EnqueueNotificationsService(outbox, { db.afterCommit(deliveryWorker::runSoon) }, notificationChanges)

    /** Delivers the notifications other features left in the outbox. */
    val runtimes = listOf(deliveryWorker)
}
