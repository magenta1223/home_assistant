package com.homeassistant.platform.notification.port.inbound

import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.sharedkernel.UserId

/**
 * 사용자별로 받은 알림을 모아 둔 알림함. 알림은 목록으로 한 번 보이면 seen, 그 알림이 가리키는 항목을 열면 read가
 * 되고, read가 된 알림은 seen이기도 하다.
 */
interface NotificationCenter {
    /** [recipient]의 최신 알림과 아직 seen이 아닌 알림 수. [before]를 주면 그 id보다 오래된 알림부터 돌려준다. */
    fun findRecent(recipient: UserId, before: Long?): NotificationPage

    /** [recipient]의 알림을 화면에 보인 가장 최신 알림의 id인 [upTo]까지 seen으로 표시한다. */
    fun markSeen(recipient: UserId, upTo: Long)

    /** [recipient]의 알림 중 [path]를 여는 것을 모두 read로 표시한다. */
    fun markReadByPath(recipient: UserId, path: String)

    /** [recipient]의 알림을 화면에 보인 가장 최신 알림의 id인 [upTo]까지 read로 표시한다. */
    fun markAllRead(recipient: UserId, upTo: Long)
}

/** 알림함의 일부인 [notifications](최신순)와, 알림함 전체에서 아직 seen이 아닌 알림 수. */
data class NotificationPage(val notifications: List<ReceivedNotification>, val unseenCount: Long)
