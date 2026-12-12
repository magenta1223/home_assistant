package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.isNull
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Clock
import java.time.Instant

/** Keeps the [NotificationOutbox] in the database [db]. */
class NotificationOutboxRepository(
    private val db: SqliteDatabases,
    private val clock: Clock = Clock.systemUTC(),
) : NotificationOutbox {

    override fun add(notifications: List<Notification>, now: Instant) {
        db.write {
            NotificationOutboxTable.batchInsert(notifications) { notification ->
                this[NotificationOutboxTable.recipientId] = notification.recipient.value
                this[NotificationOutboxTable.title] = notification.title
                this[NotificationOutboxTable.body] = notification.body
                this[NotificationOutboxTable.path] = notification.path
                this[NotificationOutboxTable.createdAt] = now.toEpochMilli()
                this[NotificationOutboxTable.nextAttemptAt] = now.toEpochMilli()
            }
        }
    }

    override fun findWaiting(now: Instant, limit: Int): List<WaitingNotification> = db.read {
        NotificationOutboxTable.selectAll()
            .where {
                NotificationOutboxTable.deliveredAt.isNull() and
                    NotificationOutboxTable.abandonedAt.isNull() and
                    (NotificationOutboxTable.nextAttemptAt lessEq now.toEpochMilli())
            }
            .orderBy(NotificationOutboxTable.id)
            .limit(limit)
            .map { it.toWaiting() }
    }

    override fun markDelivered(id: Long) {
        db.write {
            NotificationOutboxTable.update({ NotificationOutboxTable.id eq id }) {
                it[deliveredAt] = clock.millis()
            }
        }
    }

    override fun markFailed(id: Long, error: String, retryAt: Instant) {
        db.write {
            NotificationOutboxTable.update({ NotificationOutboxTable.id eq id }) {
                it[failedAttempts] = failedAttempts + 1
                it[lastError] = error.take(MAX_ERROR_LENGTH)
                it[nextAttemptAt] = retryAt.toEpochMilli()
            }
        }
    }

    override fun markAbandoned(id: Long, error: String) {
        db.write {
            NotificationOutboxTable.update({ NotificationOutboxTable.id eq id }) {
                it[failedAttempts] = failedAttempts + 1
                it[lastError] = error.take(MAX_ERROR_LENGTH)
                it[abandonedAt] = clock.millis()
            }
        }
    }

    private fun ResultRow.toWaiting() = WaitingNotification(
        id = this[NotificationOutboxTable.id],
        notification = Notification(
            recipient = UserId(this[NotificationOutboxTable.recipientId]),
            title = this[NotificationOutboxTable.title],
            body = this[NotificationOutboxTable.body],
            path = this[NotificationOutboxTable.path],
        ),
        failedAttempts = this[NotificationOutboxTable.failedAttempts],
    )

    private companion object {
        const val MAX_ERROR_LENGTH = 1_000
    }
}
