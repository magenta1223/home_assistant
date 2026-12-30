package com.homeassistant.feature.calendar.collaborator

import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.UserId

/** The notifications that tell members about their events; each opens the event it tells about on its day. */
internal object EventNotifications {
    /** Reminds [recipient] of [occurrence], which is about to start or, when it is all day, today. */
    fun upcoming(occurrence: EventOccurrence, recipient: UserId): Notification {
        val eventTitle = occurrence.event.details.title
        val path = "/schedule/calendar?event=${occurrence.event.id.value}&day=${occurrence.time.firstDay}"
        return when (val time = occurrence.time) {
            is EventTime.Timed ->
                Notification(recipient, title = "곧 시작할 일정", body = "${time.start.toLocalTime()} $eventTitle", path)
            is EventTime.AllDay -> Notification(recipient, title = "오늘 일정", body = eventTitle, path)
        }
    }
}
