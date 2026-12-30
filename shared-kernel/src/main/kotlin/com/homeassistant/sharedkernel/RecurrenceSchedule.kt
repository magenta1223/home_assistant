package com.homeassistant.sharedkernel

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * The set days something comes back on. The names and their meaning are those of RFC 5545 recurrence rules, except
 * that a day a month does not have falls on its last day, where RFC 5545 leaves that month out.
 *
 * @property frequency the period the schedule counts in.
 * @property interval how many of those periods lie from one with days of the schedule to the next.
 */
sealed interface RecurrenceSchedule {
    val frequency: RecurrenceFrequency
    val interval: Int

    /** Every [interval]th day. */
    data class Daily(override val interval: Int) : RecurrenceSchedule {
        override val frequency = RecurrenceFrequency.DAILY

        init {
            requireValidRecurrenceInterval(interval)
        }
    }

    /** [daysOfWeek] of every [interval]th week, a week starting on Monday. */
    data class Weekly(override val interval: Int, val daysOfWeek: Set<DayOfWeek>) : RecurrenceSchedule {
        override val frequency = RecurrenceFrequency.WEEKLY

        init {
            requireValidRecurrenceInterval(interval)
            require(daysOfWeek.isNotEmpty()) { "a weekly recurrence needs a day of the week" }
        }
    }

    /** The [dayOfMonth] of every [interval]th month, or its last day when it is shorter. */
    data class Monthly(override val interval: Int, val dayOfMonth: Int) : RecurrenceSchedule {
        override val frequency = RecurrenceFrequency.MONTHLY

        init {
            requireValidRecurrenceInterval(interval)
            require(dayOfMonth in 1..LONGEST_MONTH) { "a day of the month must be between 1 and $LONGEST_MONTH" }
        }
    }

    /** [day] of every [interval]th year, February 29 falling on the 28th when it has none. */
    data class Yearly(override val interval: Int, val day: MonthDay) : RecurrenceSchedule {
        override val frequency = RecurrenceFrequency.YEARLY

        init {
            requireValidRecurrenceInterval(interval)
        }
    }

    /**
     * The days of this schedule on or after [day], in order and without end. Its intervals are counted from the period
     * [origin] is in, which must not be after [day].
     */
    fun daysFrom(day: LocalDate, origin: LocalDate): Sequence<LocalDate> {
        require(day >= origin) { "a schedule has no days before its origin" }
        val firstPeriod = startOfPeriod(origin)
        val passedIntervals = frequency.unit.between(firstPeriod, day) / interval
        return generateSequence(passedIntervals) { it + 1 }
            .flatMap { daysInPeriod(firstPeriod.plus(it * interval, frequency.unit)) }
            .dropWhile { it < day }
    }

    private companion object {
        const val LONGEST_MONTH = 31
    }
}

/** The period a recurrence counts in, [unit] long. */
enum class RecurrenceFrequency(val unit: ChronoUnit) {
    DAILY(ChronoUnit.DAYS),
    WEEKLY(ChronoUnit.WEEKS),
    MONTHLY(ChronoUnit.MONTHS),
    YEARLY(ChronoUnit.YEARS),
}

/** Refuses an [interval] no recurrence may have. */
fun requireValidRecurrenceInterval(interval: Int) =
    require(interval in 1..MAX_INTERVAL) { "a recurrence interval must be between 1 and $MAX_INTERVAL" }

private const val MAX_INTERVAL = 999

private fun RecurrenceSchedule.startOfPeriod(day: LocalDate): LocalDate = when (this) {
    is RecurrenceSchedule.Daily -> day
    is RecurrenceSchedule.Weekly -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    is RecurrenceSchedule.Monthly -> day.withDayOfMonth(1)
    is RecurrenceSchedule.Yearly -> day.withDayOfYear(1)
}

/** The days of this schedule in the period that starts on [start], in order. */
private fun RecurrenceSchedule.daysInPeriod(start: LocalDate): List<LocalDate> = when (this) {
    is RecurrenceSchedule.Daily -> listOf(start)
    is RecurrenceSchedule.Weekly -> daysOfWeek.sorted().map { start.with(TemporalAdjusters.nextOrSame(it)) }
    is RecurrenceSchedule.Monthly -> listOf(start.withDayOfMonth(dayOfMonth.coerceAtMost(start.lengthOfMonth())))
    is RecurrenceSchedule.Yearly -> listOf(day.atYear(start.year))
}
