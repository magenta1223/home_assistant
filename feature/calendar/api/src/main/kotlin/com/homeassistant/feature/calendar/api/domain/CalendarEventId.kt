package com.homeassistant.feature.calendar.api.domain

import java.util.UUID

/** Identifies a calendar event. */
@JvmInline
value class CalendarEventId(val value: String) {
    init {
        require(value.isNotBlank()) { "calendarEventId is required" }
    }

    companion object {
        /** An id no calendar event has yet. */
        fun next(): CalendarEventId = CalendarEventId("event-${UUID.randomUUID()}")
    }
}
