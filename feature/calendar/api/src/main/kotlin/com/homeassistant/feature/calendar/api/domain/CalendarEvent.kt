package com.homeassistant.feature.calendar.api.domain

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * An event on the calendar of [household], RFC 5545's VEVENT. It belongs for good to the household it was created in.
 *
 * @property excludedDays the days its recurrence gives that it is left out on, RFC 5545's EXDATE.
 * @property version how many times it was saved, compared on save so one edit cannot silently overwrite another.
 */
data class CalendarEvent(
    val id: CalendarEventId,
    val household: HouseholdId,
    val details: CalendarEventDetails,
    val excludedDays: Set<LocalDate>,
    val createdBy: UserId,
    val createdAt: Instant,
    val version: Long,
) {
    init {
        require(startDaysFrom(details.time.firstDay).any()) { "an event must have an occurrence left" }
    }

    /** The last day an occurrence is on, or null when it repeats without end. */
    val lastDay: LocalDate?
        get() = if (details.recurrence != null && details.recurrence.until == null) {
            null
        } else {
            details.time.startingOn(startDaysFrom(details.time.firstDay).last()).lastDay
        }

    /** The occurrences on any day of [period], also one that started before it, in order. */
    fun occurrencesIn(period: ClosedRange<LocalDate>): List<EventOccurrence> {
        val daysAfterFirst = ChronoUnit.DAYS.between(details.time.firstDay, details.time.lastDay)
        return startDaysFrom(period.start.minusDays(daysAfterFirst))
            .takeWhile { it <= period.endInclusive }
            .map { EventOccurrence(this, details.time.startingOn(it)) }
            .toList()
    }

    /**
     * This event with [changed] in place of its details. Of the days it was left out on, those its occurrences still
     * start on stay so.
     */
    fun withDetails(changed: CalendarEventDetails): CalendarEvent = copy(
        details = changed,
        excludedDays = if (changed.recurrence == null) {
            emptySet()
        } else {
            excludedDays.filterTo(linkedSetOf(), changed::hasOccurrenceOn)
        },
    )

    /** This event without the occurrence that starts on [day], which must not be its last one. */
    fun withoutOccurrenceOn(day: LocalDate): CalendarEvent {
        require(details.hasOccurrenceOn(day) && day !in excludedDays) { "no occurrence starts on $day" }
        return copy(excludedDays = excludedDays + day)
    }

    private fun startDaysFrom(day: LocalDate): Sequence<LocalDate> =
        details.startDaysFrom(day).filterNot(excludedDays::contains)
}

/** One time [event] takes place, at [time]. An event that does not repeat has one. */
data class EventOccurrence(val event: CalendarEvent, val time: EventTime)
