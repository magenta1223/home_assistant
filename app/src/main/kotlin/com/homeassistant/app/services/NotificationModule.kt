package com.homeassistant.app.services

import com.homeassistant.adapter.inbound.scheduler.NotificationDeliveryWorker
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.platform.notification.usecase.DeliverNotificationsService
import com.homeassistant.platform.notification.usecase.PushSubscriptionsService

/** Assembles pushed notifications: the browsers that receive them and the worker that delivers them. */
internal class NotificationModule(repositories: RepositoryStores) {
    /** Keeps the browsers each user has notifications pushed to. */
    val pushSubscriptions = PushSubscriptionsService(repositories.pushSubscriptions, repositories.pushSender)

    /** Delivers the notifications other features left in the outbox. */
    val runtimes = listOf(
        NotificationDeliveryWorker(
            DeliverNotificationsService(
                repositories.notificationOutbox,
                repositories.pushSubscriptions,
                repositories.pushSender,
            ),
        ),
    )
}
