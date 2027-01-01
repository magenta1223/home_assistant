package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.platform.notification.port.outbound.NotificationRepository
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationRepositoryTest {
    @Test
    fun `a recipient finds only their own notifications, newest first`() = withNotifications { notifications ->
        assertEquals(
            listOf(received(5, LAUNDRY_NUDGED), received(3, SHOPPING_DUE), received(1, LAUNDRY_ASSIGNED)),
            notifications.findRecent(OWNER, before = null, limit = 10),
        )
    }

    @Test
    fun `older notifications follow the last one found`() = withNotifications { notifications ->
        assertEquals(listOf(5L, 3L), notifications.findRecent(OWNER, before = null, limit = 2).map { it.id })
        assertEquals(listOf(1L), notifications.findRecent(OWNER, before = 3, limit = 2).map { it.id })
    }

    @Test
    fun `notifications listed are seen but stay unread`() = withNotifications { notifications ->
        assertEquals(3, notifications.saveSeen(OWNER, upTo = 5, NOW))

        assertEquals(0, notifications.findUnseenCount(OWNER))
        assertEquals(listOf(5L, 3L, 1L), notifications.unreadIdsOf(OWNER))
    }

    @Test
    fun `a notification that came after those listed stays unseen`() = withNotifications { notifications ->
        notifications.saveSeen(OWNER, upTo = 3, NOW)

        assertEquals(1, notifications.findUnseenCount(OWNER))
    }

    @Test
    fun `opening a todo reads and sees every notification about it and none about another`() =
        withNotifications { notifications ->
            assertEquals(2, notifications.saveReadByPath(OWNER, LAUNDRY_ASSIGNED.path, NOW))

            assertEquals(listOf(3L), notifications.unreadIdsOf(OWNER))
            assertEquals(1, notifications.findUnseenCount(OWNER))
        }

    @Test
    fun `opening a todo again changes nothing`() = withNotifications { notifications ->
        notifications.saveReadByPath(OWNER, LAUNDRY_ASSIGNED.path, NOW)

        assertEquals(0, notifications.saveReadByPath(OWNER, LAUNDRY_ASSIGNED.path, NOW))
    }

    @Test
    fun `reading all leaves a notification that came after those listed unread`() = withNotifications { notifications ->
        assertEquals(2, notifications.saveReadUpTo(OWNER, upTo = 3, NOW))

        assertEquals(listOf(5L), notifications.unreadIdsOf(OWNER))
        assertEquals(1, notifications.findUnseenCount(OWNER))
    }

    @Test
    fun `what one recipient sees and reads stays new to another`() = withNotifications { notifications ->
        notifications.saveSeen(OWNER, upTo = 5, NOW)
        notifications.saveReadByPath(OWNER, LAUNDRY_ASSIGNED.path, NOW)
        notifications.saveReadUpTo(OWNER, upTo = 5, NOW)

        assertEquals(listOf(4L, 2L), notifications.unreadIdsOf(OTHER))
        assertEquals(2, notifications.findUnseenCount(OTHER))
    }

    private fun NotificationRepository.unreadIdsOf(recipient: UserId): List<Long> =
        findRecent(recipient, before = null, limit = 10).filterNot { it.read }.map { it.id }

    private fun received(id: Long, notification: Notification) =
        ReceivedNotification(id, notification, NOW, read = false)

    /** [OWNER]와 [OTHER]에게 번갈아 남긴 알림 다섯 개로 [test]를 실행한다. */
    private fun withNotifications(test: (NotificationRepository) -> Unit) {
        val path = Files.createTempFile("notifications", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            NotificationOutboxRepository(db).add(
                listOf(
                    LAUNDRY_ASSIGNED,
                    LAUNDRY_ASSIGNED.copy(recipient = OTHER),
                    SHOPPING_DUE,
                    SHOPPING_DUE.copy(recipient = OTHER),
                    LAUNDRY_NUDGED,
                ),
                NOW,
            )
            test(NotificationRepositoryImpl(db))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2027-01-01T00:00:00Z")
        val OWNER = UserId("donghoon")
        val OTHER = UserId("seungmin")
        val LAUNDRY_ASSIGNED = Notification(OWNER, "할 일이 맡겨졌어요", "빨래", "/todo?id=laundry")
        val LAUNDRY_NUDGED = Notification(OWNER, "승민님이 재촉했어요", "빨래", "/todo?id=laundry")
        val SHOPPING_DUE = Notification(OWNER, "오늘 마감인 할 일", "장보기", "/todo?id=shopping")
    }
}
