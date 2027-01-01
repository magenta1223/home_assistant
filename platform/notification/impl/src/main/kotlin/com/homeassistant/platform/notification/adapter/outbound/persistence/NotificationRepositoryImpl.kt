package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.platform.notification.port.outbound.NotificationRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Instant

/** 받은 사람이 알림을 보고 읽은 시각을 데이터베이스 [db]의 알림 내용 옆에 보관한다. */
class NotificationRepositoryImpl(private val db: SqliteDatabases) : NotificationRepository {

    override fun findRecent(recipient: UserId, before: Long?, limit: Int): List<ReceivedNotification> = db.read {
        NotificationTable.selectAll()
            .where { NotificationTable.recipientId eq recipient.value }
            .apply { before?.let { andWhere { NotificationTable.id less it } } }
            .orderBy(NotificationTable.id, SortOrder.DESC)
            .limit(limit)
            .map { it.toReceived() }
    }

    override fun findUnseenCount(recipient: UserId): Long = db.read {
        NotificationTable.selectAll().where { unseenBy(recipient) }.count()
    }

    override fun saveSeen(recipient: UserId, upTo: Long, now: Instant): Int = db.write {
        markSeen(unseenBy(recipient) and (NotificationTable.id lessEq upTo), now)
    }

    override fun saveReadByPath(recipient: UserId, path: String, now: Instant): Int =
        saveRead(recipient, NotificationTable.path eq path, now)

    override fun saveReadUpTo(recipient: UserId, upTo: Long, now: Instant): Int =
        saveRead(recipient, NotificationTable.id lessEq upTo, now)

    private fun saveRead(recipient: UserId, opened: Op<Boolean>, now: Instant): Int = db.write {
        val received = NotificationTable.recipientId eq recipient.value
        deleteWaitingDeliveries(received and opened)
        markSeen(unseenBy(recipient) and opened, now)
        NotificationTable.update({ received and NotificationTable.readAt.isNull() and opened }) {
            it[readAt] = now.toEpochMilli()
        }
    }

    private fun deleteWaitingDeliveries(read: Op<Boolean>) {
        val readIds = NotificationTable.select(NotificationTable.id).where { read }
        NotificationOutboxTable.deleteWhere { abandonedAt.isNull() and (notificationId inSubQuery readIds) }
    }

    private fun markSeen(selected: Op<Boolean>, now: Instant): Int =
        NotificationTable.update({ selected }) { it[seenAt] = now.toEpochMilli() }

    private fun unseenBy(recipient: UserId): Op<Boolean> =
        (NotificationTable.recipientId eq recipient.value) and NotificationTable.seenAt.isNull()

    private fun ResultRow.toReceived() = ReceivedNotification(
        id = this[NotificationTable.id],
        notification = toNotification(),
        receivedAt = Instant.ofEpochMilli(this[NotificationTable.createdAt]),
        read = this[NotificationTable.readAt] != null,
    )
}
