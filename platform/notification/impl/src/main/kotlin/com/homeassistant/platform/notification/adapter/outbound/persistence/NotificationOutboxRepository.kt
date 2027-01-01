package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Clock
import java.time.Instant

/** [NotificationOutbox]와 그것이 발송할 알림의 내용을 데이터베이스 [db]에 보관한다. */
class NotificationOutboxRepository(
    private val db: SqliteDatabases,
    private val clock: Clock = Clock.systemUTC(),
) : NotificationOutbox {

    override fun add(notifications: List<Notification>, now: Instant) {
        db.write {
            notifications.forEach { notification ->
                val id = NotificationTable.insert {
                    it[recipientId] = notification.recipient.value
                    it[title] = notification.title
                    it[body] = notification.body
                    it[path] = notification.path
                    it[createdAt] = now.toEpochMilli()
                }[NotificationTable.id]
                NotificationOutboxTable.insert {
                    it[notificationId] = id
                    it[nextAttemptAt] = now.toEpochMilli()
                }
            }
        }
    }

    override fun findWaiting(now: Instant, limit: Int): List<WaitingNotification> = db.read {
        NotificationOutboxTable
            .join(NotificationTable, JoinType.INNER, NotificationOutboxTable.notificationId, NotificationTable.id)
            .selectAll()
            .where {
                NotificationOutboxTable.abandonedAt.isNull() and
                    (NotificationOutboxTable.nextAttemptAt lessEq now.toEpochMilli())
            }
            .orderBy(NotificationOutboxTable.notificationId)
            .limit(limit)
            .map { it.toWaiting() }
    }

    override fun remove(id: Long) {
        db.write {
            NotificationOutboxTable.deleteWhere { notificationId eq id }
        }
    }

    override fun markFailed(id: Long, error: String, retryAt: Instant) {
        db.write {
            NotificationOutboxTable.update({ NotificationOutboxTable.notificationId eq id }) {
                it[failedAttempts] = failedAttempts + 1
                it[lastError] = error.take(MAX_ERROR_LENGTH)
                it[nextAttemptAt] = retryAt.toEpochMilli()
            }
        }
    }

    override fun markAbandoned(id: Long, error: String) {
        db.write {
            NotificationOutboxTable.update({ NotificationOutboxTable.notificationId eq id }) {
                it[failedAttempts] = failedAttempts + 1
                it[lastError] = error.take(MAX_ERROR_LENGTH)
                it[abandonedAt] = clock.millis()
            }
        }
    }

    private fun ResultRow.toWaiting() = WaitingNotification(
        id = this[NotificationOutboxTable.notificationId],
        notification = Notification(
            recipient = UserId(this[NotificationTable.recipientId]),
            title = this[NotificationTable.title],
            body = this[NotificationTable.body],
            path = this[NotificationTable.path],
        ),
        failedAttempts = this[NotificationOutboxTable.failedAttempts],
    )

    private companion object {
        const val MAX_ERROR_LENGTH = 1_000
    }
}
