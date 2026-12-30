package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.requireValidRecurrenceInterval
import java.time.LocalDate

/**
 * How often a todo comes back once it is closed.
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
            requireValidRecurrenceInterval(interval)
        }
    }

    /** Comes back on the days of [schedule], whenever it was closed. */
    data class OnSchedule(val schedule: RecurrenceSchedule) : Recurrence {
        override val frequency get() = schedule.frequency
        override val interval get() = schedule.interval
    }
}

/**
 * One round of a todo that repeats by [recurrence]. [originalDue] is the day the recurrence gave it, RFC 5545's
 * RECURRENCE-ID: rescheduling this round leaves it, so the rounds after keep to the recurrence.
 */
data class Occurrence(val recurrence: Recurrence, val originalDue: LocalDate) {
    /**
     * The round after this one, which was due on [due] and closed on [closedOn]. On a schedule it is the first day of
     * the schedule, counted from [originalDue], after all three days.
     */
    fun next(due: LocalDate, closedOn: LocalDate): Occurrence = copy(
        originalDue = when (recurrence) {
            is Recurrence.AfterCompletion -> closedOn.plus(recurrence.interval.toLong(), recurrence.frequency.unit)
            is Recurrence.OnSchedule -> {
                val passed = listOf(originalDue, due, closedOn).maxBy(LocalDate::toEpochDay)
                recurrence.schedule.daysFrom(passed.plusDays(1), originalDue).first()
            }
        },
    )
}

/** The first round of a todo that is due on [due] and repeats by this. */
fun Recurrence.startingOn(due: LocalDate?): Occurrence =
    Occurrence(this, requireNotNull(due) { "a todo that repeats needs a due day" })
