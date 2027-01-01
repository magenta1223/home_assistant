package com.homeassistant.platform.notification.port.outbound

import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.sharedkernel.UserId
import java.time.Instant

/** [NotificationOutbox]에 넣은 알림을 받은 사람이 보고 읽었는지를 저장한다. 읽은 알림은 더 발송하지 않도록 outbox에서 지운다. */
interface NotificationRepository {
    /** [recipient]의 알림을 최신순으로 최대 [limit]개 찾는다. [before]를 주면 그 id보다 오래된 것만 찾는다. */
    fun findRecent(recipient: UserId, before: Long?, limit: Int): List<ReceivedNotification>

    /** [recipient]가 아직 보지 않은 알림 수. */
    fun findUnseenCount(recipient: UserId): Long

    /** [recipient]가 아직 보지 않은 알림을 id [upTo]까지 [now]에 본 것으로 저장하고, 바뀐 개수를 돌려준다. */
    fun saveSeen(recipient: UserId, upTo: Long, now: Instant): Int

    /** [recipient]가 아직 읽지 않은 알림 중 [path]를 여는 것을 [now]에 보고 읽은 것으로 저장하고, 바뀐 개수를 돌려준다. */
    fun saveReadByPath(recipient: UserId, path: String, now: Instant): Int

    /** [recipient]가 아직 읽지 않은 알림을 id [upTo]까지 [now]에 보고 읽은 것으로 저장하고, 바뀐 개수를 돌려준다. */
    fun saveReadUpTo(recipient: UserId, upTo: Long, now: Instant): Int
}
