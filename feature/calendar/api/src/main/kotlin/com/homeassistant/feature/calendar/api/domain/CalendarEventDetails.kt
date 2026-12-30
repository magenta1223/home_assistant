package com.homeassistant.feature.calendar.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/**
 * What an event is about, as whoever may change it sets it.
 *
 * @property time when it is; when it repeats, when its first occurrence is.
 * @property access who can see it.
 * @property recurrence the days it comes back on; null when it is only once.
 */
data class CalendarEventDetails(
    val title: String,
    val time: EventTime,
    val place: String,
    val memo: String,
    val participants: Set<UserId>,
    val access: AccessControl,
    val recurrence: EventRecurrence?,
) {
    init {
        require(title.isNotBlank()) { "title is required" }
        require(title.length <= MAX_TITLE_LENGTH) { "title must be at most $MAX_TITLE_LENGTH characters" }
        require(place.length <= MAX_PLACE_LENGTH) { "place must be at most $MAX_PLACE_LENGTH characters" }
        require(memo.length <= MAX_MEMO_LENGTH) { "memo must be at most $MAX_MEMO_LENGTH characters" }
        require(maxOf(time.lastDay, recurrence?.until ?: time.lastDay).year <= MAX_YEAR) {
            "an event must end by the year $MAX_YEAR"
        }
        require(recurrence == null || hasOccurrenceOn(time.firstDay)) {
            "a repeating event must start on a day it repeats on, no later than its last"
        }
    }

    /** Whether an occurrence starts on [day]. */
    internal fun hasOccurrenceOn(day: LocalDate): Boolean = startDaysFrom(day).firstOrNull() == day

    /** The days on or after [day] an occurrence starts on, in order; without end when it repeats without one. */
    internal fun startDaysFrom(day: LocalDate): Sequence<LocalDate> {
        val first = time.firstDay
        return if (recurrence == null) {
            sequenceOf(first).filter { it >= day }
        } else {
            recurrence.schedule.daysFrom(maxOf(day, first), origin = first)
                .takeWhile { recurrence.until == null || it <= recurrence.until }
        }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 200
        const val MAX_PLACE_LENGTH = 200
        const val MAX_MEMO_LENGTH = 4_000
        const val MAX_YEAR = 9_999
    }
}

/** Comes back on the days of [schedule], the last time on or before [until], or without end when that is null. */
data class EventRecurrence(val schedule: RecurrenceSchedule, val until: LocalDate?)
