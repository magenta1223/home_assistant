package com.homeassistant.feature.calendar.domain

import com.homeassistant.feature.calendar.api.domain.EventTime
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/** How long before its start a timed occurrence is reminded of. */
internal val REMINDER_LEAD: Duration = Duration.parse("PT30M")

/** From when on its first day an all-day occurrence is reminded of. */
private val ALL_DAY_REMINDER_TIME: LocalTime = LocalTime.parse("09:00")

/**
 * Whether [now] is when to remind of an occurrence at this time: from [REMINDER_LEAD] before a timed one until it
 * starts, and from 9 AM to the end of the first day of an all-day one.
 */
internal fun EventTime.isToBeRemindedOfAt(now: LocalDateTime): Boolean = when (this) {
    is EventTime.Timed -> now >= start - REMINDER_LEAD && now < start
    is EventTime.AllDay -> now >= firstDay.atTime(ALL_DAY_REMINDER_TIME) && now < firstDay.plusDays(1).atStartOfDay()
}
