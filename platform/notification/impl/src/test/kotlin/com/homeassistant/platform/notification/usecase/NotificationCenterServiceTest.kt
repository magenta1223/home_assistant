package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.platform.notification.port.outbound.NotificationRepository
import com.homeassistant.sharedkernel.UserId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationCenterServiceTest {
    private val told = mutableListOf<Set<UserId>>()

    @Test
    fun `the other open pages of a recipient are told of what was seen or read`() {
        val center = NotificationCenterService(ChangingEachTime(count = 1), { told += it })

        center.markSeen(OWNER, upTo = 1)
        center.markReadByPath(OWNER, "/todo?id=todo-1")
        center.markAllRead(OWNER, upTo = 1)

        assertEquals(List(3) { setOf(OWNER) }, told)
    }

    @Test
    fun `no page is told when nothing changed, so pages that mark again on each signal come to rest`() {
        val center = NotificationCenterService(ChangingEachTime(count = 0), { told += it })

        center.markSeen(OWNER, upTo = 1)
        center.markReadByPath(OWNER, "/todo?id=todo-1")
        center.markAllRead(OWNER, upTo = 1)

        assertEquals(emptyList(), told)
    }

    /** 저장할 때마다 알림 [count]개가 바뀐 것으로 답한다. */
    private class ChangingEachTime(private val count: Int) : NotificationRepository {
        override fun findRecent(recipient: UserId, before: Long?, limit: Int): List<ReceivedNotification> =
            error("unused")

        override fun findUnseenCount(recipient: UserId): Long = error("unused")
        override fun saveSeen(recipient: UserId, upTo: Long, now: Instant): Int = count
        override fun saveReadByPath(recipient: UserId, path: String, now: Instant): Int = count
        override fun saveReadUpTo(recipient: UserId, upTo: Long, now: Instant): Int = count
    }

    private companion object {
        val OWNER = UserId("donghoon")
    }
}
