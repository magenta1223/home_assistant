package com.homeassistant.feature.calendar.adapter.outbound.persistence

import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

/** Sets the columns of [CalendarEventTable] that keep [recurrence], all null for an event that does not repeat. */
internal fun UpdateBuilder<*>.setRecurrence(recurrence: EventRecurrence?) {
    val schedule = recurrence?.schedule
    this[CalendarEventTable.repeatFrequency] = schedule?.frequency?.name
    this[CalendarEventTable.repeatInterval] = schedule?.interval?.toLong()
    this[CalendarEventTable.repeatDaysOfWeek] =
        (schedule as? RecurrenceSchedule.Weekly)?.daysOfWeek?.sorted()?.joinToString(",", transform = DayOfWeek::name)
    this[CalendarEventTable.repeatDayOfMonth] = when (schedule) {
        is RecurrenceSchedule.Monthly -> schedule.dayOfMonth.toLong()
        is RecurrenceSchedule.Yearly -> schedule.day.dayOfMonth.toLong()
        else -> null
    }
    this[CalendarEventTable.repeatMonth] = (schedule as? RecurrenceSchedule.Yearly)?.day?.monthValue?.toLong()
    this[CalendarEventTable.repeatUntil] = recurrence?.until?.toString()
}

/** How the event of this row repeats, or null when it does not. */
internal fun ResultRow.toRecurrence(): EventRecurrence? = this[CalendarEventTable.repeatFrequency]?.let {
    EventRecurrence(
        schedule = toSchedule(RecurrenceFrequency.valueOf(it)),
        until = this[CalendarEventTable.repeatUntil]?.let(LocalDate::parse),
    )
}

private fun ResultRow.toSchedule(frequency: RecurrenceFrequency): RecurrenceSchedule {
    val interval = checkNotNull(this[CalendarEventTable.repeatInterval]).toInt()
    return when (frequency) {
        RecurrenceFrequency.DAILY -> RecurrenceSchedule.Daily(interval)
        RecurrenceFrequency.WEEKLY -> RecurrenceSchedule.Weekly(
            interval,
            checkNotNull(this[CalendarEventTable.repeatDaysOfWeek]).split(',')
                .mapTo(linkedSetOf(), DayOfWeek::valueOf),
        )
        RecurrenceFrequency.MONTHLY -> RecurrenceSchedule.Monthly(interval, dayOfMonth())
        RecurrenceFrequency.YEARLY -> RecurrenceSchedule.Yearly(
            interval,
            MonthDay.of(checkNotNull(this[CalendarEventTable.repeatMonth]).toInt(), dayOfMonth()),
        )
    }
}

private fun ResultRow.dayOfMonth(): Int = checkNotNull(this[CalendarEventTable.repeatDayOfMonth]).toInt()
