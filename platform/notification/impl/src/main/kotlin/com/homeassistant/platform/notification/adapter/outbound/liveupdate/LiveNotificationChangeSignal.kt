package com.homeassistant.platform.notification.adapter.outbound.liveupdate

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.notification.port.outbound.NotificationChangeSignal
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId

/** [db]의 transaction이 commit된 뒤, 알림이 바뀌었다는 live update를 [publishLiveUpdate]로 보낸다. */
class LiveNotificationChangeSignal(
    private val db: SqliteDatabases,
    private val publishLiveUpdate: PublishLiveUpdate,
) : NotificationChangeSignal {
    override fun tellAfterCommit(recipients: Set<UserId>) =
        db.afterCommit { publishLiveUpdate.publish(NOTIFICATIONS, recipients) }

    private companion object {
        val NOTIFICATIONS = LiveUpdateTopic("notifications")
    }
}
