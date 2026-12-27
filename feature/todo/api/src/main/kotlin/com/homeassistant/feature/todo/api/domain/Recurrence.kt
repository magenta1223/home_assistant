package com.homeassistant.feature.todo.api.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * How often a todo comes back once it is closed. The names and their meaning are those of RFC 5545 recurrence rules,
 * and a day a month does not have falls on its last day.
 *
 * @property frequency the period the recurrence counts in.
 * @property interval how many of those periods lie from one round to the next.
 */
sealed interface Recurrence {
    val frequency: RecurrenceFrequency
    val interval: Int

    /** Comes back [interval] periods after the day it was closed, whenever it was due. */
    data class AfterCompletion(
        override val frequency: RecurrenceFrequency,
        override val interval: Int,
    ) : Recurrence {
        init {
            requireValidInterval(interval)
        }
    }

    /** Comes back on set days, whenever it was closed. */
    sealed interface OnSchedule : Recurrence

    /** On every [interval]th day. */
    data class Daily(override val interval: Int) : OnSchedule {
        override val frequency = RecurrenceFrequency.DAILY

        init {
            requireValidInterval(interval)
        }
    }

    /** On [daysOfWeek] of every [interval]th week, a week starting on Monday. */
    data class Weekly(override val interval: Int, val daysOfWeek: Set<DayOfWeek>) : OnSchedule {
        override val frequency = RecurrenceFrequency.WEEKLY

        init {
            requireValidInterval(interval)
            require(daysOfWeek.isNotEmpty()) { "a weekly recurrence needs a day of the week" }
        }
    }

    /** On the [dayOfMonth] of every [interval]th month, or its last day when it is shorter. */
    data class Monthly(override val interval: Int, val dayOfMonth: Int) : OnSchedule {
        override val frequency = RecurrenceFrequency.MONTHLY

        init {
            requireValidInterval(interval)
            require(dayOfMonth in 1..LONGEST_MONTH) { "a day of the month must be between 1 and $LONGEST_MONTH" }
        }
    }

    /** On [day] of every [interval]th year, February 29 falling on the 28th when it has none. */
    data class Yearly(override val interval: Int, val day: MonthDay) : OnSchedule {
        override val frequency = RecurrenceFrequency.YEARLY

        init {
            requireValidInterval(interval)
        }
    }

    companion object {
        private const val MAX_INTERVAL = 999
        private const val LONGEST_MONTH = 31

        private fun requireValidInterval(interval: Int) =
            require(interval in 1..MAX_INTERVAL) { "a recurrence interval must be between 1 and $MAX_INTERVAL" }
    }
}

/** The period a recurrence counts in. */
enum class RecurrenceFrequency(internal val unit: ChronoUnit) {
    DAILY(ChronoUnit.DAYS),
    WEEKLY(ChronoUnit.WEEKS),
    MONTHLY(ChronoUnit.MONTHS),
    YEARLY(ChronoUnit.YEARS),
}

/**
 * One round of a todo that repeats by [recurrence]. [originalDue] is the day the recurrence gave it, RFC 5545's
 * RECURRENCE-ID: rescheduling this round leaves it, so the rounds after keep to the recurrence.
 */
data class Occurrence(val recurrence: Recurrence, val originalDue: LocalDate) {
    /**
     * The round after this one, which was due on [due] and closed on [closedOn]. On a schedule it is the first day of
     * the recurrence, counted from [originalDue], after all three days.
     */
    fun next(due: LocalDate, closedOn: LocalDate): Occurrence = copy(
        originalDue = when (recurrence) {
            is Recurrence.AfterCompletion -> closedOn.plus(recurrence.interval.toLong(), recurrence.frequency.unit)
            is Recurrence.OnSchedule ->
                recurrence.firstDayAfter(listOf(originalDue, due, closedOn).maxBy(LocalDate::toEpochDay), originalDue)
        },
    )
}

/** The first round of a todo that is due on [due] and repeats by this. */
fun Recurrence.startingOn(due: LocalDate?): Occurrence =
    Occurrence(this, requireNotNull(due) { "a todo that repeats needs a due day" })

/** The first day of this schedule after [day], with its intervals counted from the period [origin] is in. */
private fun Recurrence.OnSchedule.firstDayAfter(day: LocalDate, origin: LocalDate): LocalDate {
    val firstPeriod = startOfPeriod(origin)
    val passedIntervals = frequency.unit.between(firstPeriod, day) / interval
    return generateSequence(passedIntervals) { it + 1 }
        .flatMap { daysInPeriod(firstPeriod.plus(it * interval, frequency.unit)) }
        .first { it > day }
}

private fun Recurrence.OnSchedule.startOfPeriod(day: LocalDate): LocalDate = when (this) {
    is Recurrence.Daily -> day
    is Recurrence.Weekly -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    is Recurrence.Monthly -> day.withDayOfMonth(1)
    is Recurrence.Yearly -> day.withDayOfYear(1)
}

/** The days of this schedule in the period that starts on [start], in order. */
private fun Recurrence.OnSchedule.daysInPeriod(start: LocalDate): List<LocalDate> = when (this) {
    is Recurrence.Daily -> listOf(start)
    is Recurrence.Weekly -> daysOfWeek.sorted().map { start.with(TemporalAdjusters.nextOrSame(it)) }
    is Recurrence.Monthly -> listOf(start.withDayOfMonth(dayOfMonth.coerceAtMost(start.lengthOfMonth())))
    is Recurrence.Yearly -> listOf(day.atYear(start.year))
}
