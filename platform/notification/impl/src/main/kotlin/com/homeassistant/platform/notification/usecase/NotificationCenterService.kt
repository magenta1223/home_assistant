package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.port.inbound.NotificationCenter
import com.homeassistant.platform.notification.port.inbound.NotificationPage
import com.homeassistant.platform.notification.port.outbound.NotificationChangeSignal
import com.homeassistant.platform.notification.port.outbound.NotificationRepository
import com.homeassistant.sharedkernel.UserId
import java.time.Clock

/** 받은 사람이 보고 읽은 알림을 [notifications]에 저장하고, 바뀌면 [changes]로 그 사람의 열려 있는 화면에 알린다. */
class NotificationCenterService(
    private val notifications: NotificationRepository,
    private val changes: NotificationChangeSignal,
    private val clock: Clock = Clock.systemUTC(),
) : NotificationCenter {
    override fun findRecent(recipient: UserId, before: Long?): NotificationPage = NotificationPage(
        notifications = notifications.findRecent(recipient, before, PAGE_SIZE),
        unseenCount = notifications.findUnseenCount(recipient),
    )

    override fun markSeen(recipient: UserId, upTo: Long) =
        tellWhenChanged(recipient, notifications.saveSeen(recipient, upTo, clock.instant()))

    override fun markReadByPath(recipient: UserId, path: String) =
        tellWhenChanged(recipient, notifications.saveReadByPath(recipient, path, clock.instant()))

    override fun markAllRead(recipient: UserId, upTo: Long) =
        tellWhenChanged(recipient, notifications.saveReadUpTo(recipient, upTo, clock.instant()))

    /** 화면은 신호를 받을 때마다 다시 조회하고 다시 표시할 수 있으므로, 실제로 바뀐 것이 있을 때만 신호를 보낸다. */
    private fun tellWhenChanged(recipient: UserId, changedCount: Int) {
        if (changedCount > 0) changes.tellAfterCommit(setOf(recipient))
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
