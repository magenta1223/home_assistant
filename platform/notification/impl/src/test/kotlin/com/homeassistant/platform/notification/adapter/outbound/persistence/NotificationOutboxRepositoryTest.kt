package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationOutboxRepositoryTest {
    @Test
    fun `added notifications wait oldest first with what they say`() = withOutbox { outbox ->
        outbox.add(listOf(ASSIGNED, DUE), NOW)

        assertEquals(
            listOf(WaitingNotification(1, ASSIGNED, 0), WaitingNotification(2, DUE, 0)),
            outbox.findWaiting(NOW, limit = 10),
        )
    }

    @Test
    fun `a notification that failed waits until its next try`() = withOutbox { outbox ->
        outbox.add(listOf(ASSIGNED), NOW)
        val retryAt = NOW.plusSeconds(60)

        outbox.markFailed(1, "push service unreachable", retryAt)

        assertEquals(emptyList(), outbox.findWaiting(NOW, limit = 10))
        assertEquals(listOf(WaitingNotification(1, ASSIGNED, 1)), outbox.findWaiting(retryAt, limit = 10))
    }

    @Test
    fun `a delivered notification leaves no row behind`() = withDatabase { db ->
        val outbox = NotificationOutboxRepository(db)
        outbox.add(listOf(ASSIGNED, DUE), NOW)

        outbox.remove(1)

        assertEquals(listOf(2L), outboxIds(db))
    }

    @Test
    fun `a notification given up is kept with its error`() = withDatabase { db ->
        val outbox = NotificationOutboxRepository(db)
        outbox.add(listOf(ASSIGNED), NOW)

        outbox.markAbandoned(1, "push service unreachable")

        val lastErrors = db.read { NotificationOutboxTable.selectAll().map { it[NotificationOutboxTable.lastError] } }
        assertEquals(listOf<String?>("push service unreachable"), lastErrors)
    }

    @Test
    fun `a notification given up no longer waits`() = withOutbox { outbox ->
        outbox.add(listOf(ASSIGNED, DUE), NOW)

        outbox.markAbandoned(1, "push service unreachable")

        assertEquals(listOf(WaitingNotification(2, DUE, 0)), outbox.findWaiting(NOW, limit = 10))
    }

    @Test
    fun `a notification read before it was pushed leaves no row behind`() = withDatabase { db ->
        val outbox = NotificationOutboxRepository(db)
        outbox.add(listOf(ASSIGNED, DUE), NOW)

        NotificationRepositoryImpl(db).saveReadByPath(ASSIGNED.recipient, ASSIGNED.path, NOW)

        assertEquals(listOf(2L), outboxIds(db))
    }

    @Test
    fun `a notification given up keeps its error after it was read`() = withDatabase { db ->
        val outbox = NotificationOutboxRepository(db)
        outbox.add(listOf(ASSIGNED), NOW)
        outbox.markAbandoned(1, "push service unreachable")

        NotificationRepositoryImpl(db).saveReadByPath(ASSIGNED.recipient, ASSIGNED.path, NOW)

        assertEquals(listOf(1L), outboxIds(db))
    }

    private fun outboxIds(db: SqliteDatabases): List<Long> =
        db.read { NotificationOutboxTable.selectAll().map { it[NotificationOutboxTable.notificationId] } }

    private fun withOutbox(test: (NotificationOutbox) -> Unit) = withDatabase { test(NotificationOutboxRepository(it)) }

    private fun withDatabase(test: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("notification-outbox", ".db")
        try {
            test(DatabaseFactory.init(path.toString()))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2027-01-01T00:00:00Z")
        val OWNER = UserId("donghoon")
        val ASSIGNED = Notification(OWNER, "할 일이 맡겨졌어요", "분리수거", "/todo?id=todo-1")
        val DUE = Notification(OWNER, "오늘 마감인 할 일", "장보기", "/todo?id=todo-2")
    }
}
