package com.homeassistant.feature.todo.adapter.inbound.mcp

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.MonthDay

/** The basis of a recurrence on the days its rule sets. */
internal const val SCHEDULE = "schedule"

/** The basis of a recurrence counted from the day a round is closed. */
internal const val COMPLETION = "completion"

/**
 * The recurrence that [rule] is on [basis], or on [SCHEDULE] when none is given. The rule is one of RFC 5545 with FREQ,
 * INTERVAL and, on [SCHEDULE], the BYDAY of a weekly one, the BYMONTHDAY of a monthly one or the BYMONTH and BYMONTHDAY
 * of a yearly one; any other part is refused.
 */
internal fun recurrenceOf(rule: String, basis: String?): Recurrence {
    val written = rule.uppercase().split(';')
    val parts = written.associate { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
    require(parts.size == written.size) { "a rule takes each part once" }
    return when (basis) {
        null, SCHEDULE -> Recurrence.OnSchedule(scheduleOf(parts))
        COMPLETION -> afterCompletion(parts)
        else -> throw IllegalArgumentException("the basis must be $SCHEDULE or $COMPLETION, not $basis")
    }
}

/** This recurrence as the rule [recurrenceOf] reads, followed by its basis when that is [COMPLETION]. */
internal fun Recurrence.asRule(): String {
    val rest = when (this) {
        is Recurrence.OnSchedule -> schedule.dayParts()
        is Recurrence.AfterCompletion -> " from $COMPLETION"
    }
    return "$FREQ=$frequency;$INTERVAL=$interval$rest"
}

/** The parts that name the days of this schedule, each after a semicolon. */
private fun RecurrenceSchedule.dayParts(): String = when (this) {
    is RecurrenceSchedule.Daily -> ""
    is RecurrenceSchedule.Weekly -> ";$BYDAY=" + daysOfWeek.sorted().joinToString(",") { it.code }
    is RecurrenceSchedule.Monthly -> ";$BYMONTHDAY=$dayOfMonth"
    is RecurrenceSchedule.Yearly -> ";$BYMONTH=${day.monthValue};$BYMONTHDAY=${day.dayOfMonth}"
}

private fun scheduleOf(parts: Map<String, String>): RecurrenceSchedule {
    val interval = parts.interval()
    return when (parts.frequency()) {
        RecurrenceFrequency.DAILY -> {
            parts.requireOnly()
            RecurrenceSchedule.Daily(interval)
        }
        RecurrenceFrequency.WEEKLY -> {
            parts.requireOnly(BYDAY)
            RecurrenceSchedule.Weekly(interval, parts.getValue(BYDAY).split(',').mapTo(linkedSetOf(), ::dayOfWeek))
        }
        RecurrenceFrequency.MONTHLY -> {
            parts.requireOnly(BYMONTHDAY)
            RecurrenceSchedule.Monthly(interval, parts.number(BYMONTHDAY))
        }
        RecurrenceFrequency.YEARLY -> {
            parts.requireOnly(BYMONTH, BYMONTHDAY)
            RecurrenceSchedule.Yearly(interval, dayOfYear(parts.number(BYMONTH), parts.number(BYMONTHDAY)))
        }
    }
}

private fun afterCompletion(parts: Map<String, String>): Recurrence.AfterCompletion {
    parts.requireOnly()
    return Recurrence.AfterCompletion(parts.frequency(), parts.interval())
}

private fun Map<String, String>.frequency(): RecurrenceFrequency =
    RecurrenceFrequency.entries.firstOrNull { it.name == get(FREQ) }
        ?: throw IllegalArgumentException("$FREQ must be one of ${RecurrenceFrequency.entries.joinToString()}")

private fun Map<String, String>.interval(): Int = if (INTERVAL in this) number(INTERVAL) else 1

private fun Map<String, String>.number(part: String): Int =
    requireNotNull(getValue(part).toIntOrNull()) { "$part must be a number" }

/** Refuses a rule that lacks one of [dayParts] or has a part besides them, FREQ and INTERVAL. */
private fun Map<String, String>.requireOnly(vararg dayParts: String) =
    require(keys - FREQ - INTERVAL == dayParts.toSet()) {
        "a rule of $FREQ=${get(FREQ)} takes $INTERVAL and ${dayParts.joinToString().ifEmpty { "nothing else" }}"
    }

private fun dayOfYear(month: Int, dayOfMonth: Int): MonthDay =
    try {
        MonthDay.of(month, dayOfMonth)
    } catch (error: DateTimeException) {
        throw IllegalArgumentException("$BYMONTH and $BYMONTHDAY must be a day of the year", error)
    }

private fun dayOfWeek(code: String): DayOfWeek =
    DayOfWeek.entries.firstOrNull { it.code == code.trim() }
        ?: throw IllegalArgumentException("$BYDAY must be among ${DayOfWeek.entries.joinToString { it.code }}")

private val DayOfWeek.code: String get() = name.take(2)

private const val FREQ = "FREQ"
private const val INTERVAL = "INTERVAL"
private const val BYDAY = "BYDAY"
private const val BYMONTH = "BYMONTH"
private const val BYMONTHDAY = "BYMONTHDAY"
