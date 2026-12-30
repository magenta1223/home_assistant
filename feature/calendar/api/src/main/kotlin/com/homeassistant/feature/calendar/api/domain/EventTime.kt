package com.homeassistant.feature.calendar.api.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** When an occurrence of an event is, in the household's time zone. */
sealed interface EventTime {
    /** When it starts; an all-day one at the midnight that begins its first day. */
    val startsAt: LocalDateTime

    /** The day it starts on. */
    val firstDay: LocalDate

    /** The last day it is on. */
    val lastDay: LocalDate

    /** The same time of day and length, starting on [day]. */
    fun startingOn(day: LocalDate): EventTime

    /** From [start] to [end]. One that ends at midnight is not on the day that begins then. */
    data class Timed(val start: LocalDateTime, val end: LocalDateTime) : EventTime {
        init {
            require(end > start) { "an event must end after it starts" }
        }

        override val startsAt: LocalDateTime get() = start
        override val firstDay: LocalDate get() = start.toLocalDate()
        override val lastDay: LocalDate get() = end.minusNanos(1).toLocalDate()

        override fun startingOn(day: LocalDate): Timed {
            val daysLater = ChronoUnit.DAYS.between(firstDay, day)
            return Timed(start.plusDays(daysLater), end.plusDays(daysLater))
        }
    }

    /** All day, from [firstDay] to [lastDay]. */
    data class AllDay(override val firstDay: LocalDate, override val lastDay: LocalDate) : EventTime {
        init {
            require(lastDay >= firstDay) { "an event must not end before it starts" }
        }

        override val startsAt: LocalDateTime get() = firstDay.atStartOfDay()

        override fun startingOn(day: LocalDate): AllDay =
            AllDay(day, lastDay.plusDays(ChronoUnit.DAYS.between(firstDay, day)))
    }
}
