package com.homeassistant.app.services

import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.notification.adapter.inbound.scheduler.NotificationDeliveryWorker
import com.homeassistant.platform.notification.adapter.outbound.persistence.NotificationOutboxRepository
import com.homeassistant.platform.notification.adapter.outbound.persistence.PushSubscriptionRepositoryImpl
import com.homeassistant.platform.notification.adapter.outbound.persistence.WebPushKeyStore
import com.homeassistant.platform.notification.adapter.outbound.push.WebPushSender
import com.homeassistant.platform.notification.usecase.DeliverNotificationsService
import com.homeassistant.platform.notification.usecase.EnqueueNotificationsService
import com.homeassistant.platform.notification.usecase.PushSubscriptionsService
import com.homeassistant.platform.persistence.SqliteDatabases

/** Assembles pushed notifications over [db]: the browsers that receive them and the worker that delivers them. */
internal class NotificationModule(db: SqliteDatabases) {
    private val subscriptions = PushSubscriptionRepositoryImpl(db)
    private val outbox = NotificationOutboxRepository(db)

    /** Pushes notifications, signed with the key pair kept in [db]. */
    private val pushSender = WebPushSender(AppConfig.WEB_PUSH_SUBJECT, WebPushKeyStore(db))

    /** Keeps the browsers each user has notifications pushed to. */
    val pushSubscriptions = PushSubscriptionsService(subscriptions, pushSender)

    /** Leaves the notifications other features send in the outbox, inside the transaction of their change. */
    val enqueueNotifications = EnqueueNotificationsService(outbox)

    /** Delivers the notifications other features left in the outbox. */
    val runtimes = listOf(NotificationDeliveryWorker(DeliverNotificationsService(outbox, subscriptions, pushSender)))
}
