package com.homeassistant.platform.notification.api.domain

import java.time.Instant

/** [receivedAt]에 받아 [id]로 보관하는 [notification]. 받은 사람이 그 알림이 가리키는 항목을 열었으면 [read]가 true다. */
data class ReceivedNotification(
    val id: Long,
    val notification: Notification,
    val receivedAt: Instant,
    val read: Boolean,
)
