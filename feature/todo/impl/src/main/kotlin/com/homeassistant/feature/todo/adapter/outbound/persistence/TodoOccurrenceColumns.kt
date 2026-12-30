package com.homeassistant.feature.todo.adapter.outbound.persistence

import com.homeassistant.feature.todo.api.domain.Occurrence
import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

private const val ON_SCHEDULE = "SCHEDULE"
private const val AFTER_COMPLETION = "COMPLETION"

/** Sets the columns of [TodoTable] that keep [occurrence], all null for a todo that does not repeat. */
internal fun UpdateBuilder<*>.setOccurrence(occurrence: Occurrence?) {
    val recurrence = occurrence?.recurrence
    val schedule = (recurrence as? Recurrence.OnSchedule)?.schedule
    this[TodoTable.repeatBasis] = when (recurrence) {
        null -> null
        is Recurrence.AfterCompletion -> AFTER_COMPLETION
        is Recurrence.OnSchedule -> ON_SCHEDULE
    }
    this[TodoTable.repeatFrequency] = recurrence?.frequency?.name
    this[TodoTable.repeatInterval] = recurrence?.interval?.toLong()
    this[TodoTable.repeatDaysOfWeek] =
        (schedule as? RecurrenceSchedule.Weekly)?.daysOfWeek?.sorted()?.joinToString(",", transform = DayOfWeek::name)
    this[TodoTable.repeatDayOfMonth] = when (schedule) {
        is RecurrenceSchedule.Monthly -> schedule.dayOfMonth.toLong()
        is RecurrenceSchedule.Yearly -> schedule.day.dayOfMonth.toLong()
        else -> null
    }
    this[TodoTable.repeatMonth] = (schedule as? RecurrenceSchedule.Yearly)?.day?.monthValue?.toLong()
    this[TodoTable.originalDueDate] = occurrence?.originalDue?.toString()
}

/** The round the todo of this row is, or null when it does not repeat. */
internal fun ResultRow.toOccurrence(): Occurrence? = this[TodoTable.repeatBasis]?.let { basis ->
    val frequency = RecurrenceFrequency.valueOf(checkNotNull(this[TodoTable.repeatFrequency]))
    val interval = checkNotNull(this[TodoTable.repeatInterval]).toInt()
    Occurrence(
        recurrence = when (basis) {
            AFTER_COMPLETION -> Recurrence.AfterCompletion(frequency, interval)
            ON_SCHEDULE -> Recurrence.OnSchedule(toSchedule(frequency, interval))
            else -> error("unknown repeat basis: $basis")
        },
        originalDue = LocalDate.parse(checkNotNull(this[TodoTable.originalDueDate])),
    )
}

private fun ResultRow.toSchedule(frequency: RecurrenceFrequency, interval: Int): RecurrenceSchedule =
    when (frequency) {
        RecurrenceFrequency.DAILY -> RecurrenceSchedule.Daily(interval)
        RecurrenceFrequency.WEEKLY -> RecurrenceSchedule.Weekly(
            interval,
            checkNotNull(this[TodoTable.repeatDaysOfWeek]).split(',').mapTo(linkedSetOf(), DayOfWeek::valueOf),
        )
        RecurrenceFrequency.MONTHLY -> RecurrenceSchedule.Monthly(interval, dayOfMonth())
        RecurrenceFrequency.YEARLY ->
            RecurrenceSchedule.Yearly(
                interval,
                MonthDay.of(checkNotNull(this[TodoTable.repeatMonth]).toInt(), dayOfMonth()),
            )
    }

private fun ResultRow.dayOfMonth(): Int = checkNotNull(this[TodoTable.repeatDayOfMonth]).toInt()
