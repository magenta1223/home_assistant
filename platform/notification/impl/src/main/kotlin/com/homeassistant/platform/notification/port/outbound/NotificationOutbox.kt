package com.homeassistant.platform.notification.port.outbound

import com.homeassistant.platform.notification.api.domain.Notification
import java.time.Instant

/**
 * The notifications other features left to be pushed, each written in the same transaction as the change it tells
 * about, so none is lost when pushing fails or the application stops.
 */
interface NotificationOutbox {
    /** Adds [notifications], due at [now], inside the caller's transaction when there is one. */
    fun add(notifications: List<Notification>, now: Instant)

    /** 포기하지 않은 알림 중 다음 시도 시각이 [now]까지 온 것을 오래된 순으로 최대 [limit]개 돌려준다. */
    fun findWaiting(now: Instant, limit: Int): List<WaitingNotification>

    /** 발송을 마친 알림 [id]를 outbox에서 지운다. */
    fun remove(id: Long)

    /** Records that pushing the notification [id] failed with [error], to be tried again at [retryAt]. */
    fun markFailed(id: Long, error: String, retryAt: Instant)

    /** Records that pushing the notification [id] failed with [error] once too often to try again. */
    fun markAbandoned(id: Long, error: String)
}

/** The outbox entry [id] holding [notification], whose pushing failed [failedAttempts] times so far. */
data class WaitingNotification(val id: Long, val notification: Notification, val failedAttempts: Int)
