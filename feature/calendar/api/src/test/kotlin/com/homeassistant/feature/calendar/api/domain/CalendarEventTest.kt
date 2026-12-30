package com.homeassistant.feature.calendar.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CalendarEventTest {
    @Test
    fun `an event that does not repeat has one occurrence, on every period it shares a day with`() {
        val trip = event(allDay("2027-01-15", "2027-01-17"))

        assertEquals(listOf("2027-01-15"), trip.startsIn("2027-01-01", "2027-01-15"))
        assertEquals(listOf("2027-01-15"), trip.startsIn("2027-01-17", "2027-01-31"))
        assertEquals(emptyList(), trip.startsIn("2027-01-18", "2027-01-31"))
    }

    @Test
    fun `an event that ends at midnight is not on the day that begins then`() {
        val party = event(timed("2027-01-15T20:00", "2027-01-16T00:00"))

        assertEquals(emptyList(), party.startsIn("2027-01-16", "2027-01-16"))
        assertEquals(LocalDate.of(2027, 1, 15), party.lastDay)
    }

    @Test
    fun `each occurrence keeps the time of day and the length of the first`() {
        val lesson = event(timed("2027-01-05T17:00", "2027-01-05T18:00"), weekly(DayOfWeek.TUESDAY))

        val occurrences = lesson.occurrencesIn(day("2027-01-12")..day("2027-01-19"))

        assertEquals(
            listOf(timed("2027-01-12T17:00", "2027-01-12T18:00"), timed("2027-01-19T17:00", "2027-01-19T18:00")),
            occurrences.map { it.time },
        )
    }

    @Test
    fun `an occurrence that started before the period and lasts into it is in it`() {
        val weekend = event(allDay("2027-01-02", "2027-01-03"), weekly(DayOfWeek.SATURDAY))

        assertEquals(listOf("2027-01-09"), weekend.startsIn("2027-01-10", "2027-01-15"))
    }

    @Test
    fun `nothing occurs before the first occurrence or after the last day it repeats until`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY, until = "2027-01-19"))

        assertEquals(listOf("2027-01-05", "2027-01-12", "2027-01-19"), lesson.startsIn("2026-12-01", "2027-03-01"))
    }

    @Test
    fun `a day a month lacks falls on its last day`() {
        val payday = event(allDay("2027-01-31"), EventRecurrence(RecurrenceSchedule.Monthly(1, 31), until = null))
        val leapBirthday = event(
            allDay("2028-02-29"),
            EventRecurrence(RecurrenceSchedule.Yearly(1, MonthDay.of(2, 29)), until = null),
        )

        assertEquals(listOf("2027-02-28", "2027-03-31"), payday.startsIn("2027-02-01", "2027-03-31"))
        assertEquals(listOf("2029-02-28"), leapBirthday.startsIn("2029-01-01", "2029-12-31"))
    }

    @Test
    fun `its last day is the last one its last occurrence is on, past the day it repeats until`() {
        val weekends = weekly(DayOfWeek.SATURDAY, until = "2027-01-09")

        assertEquals(LocalDate.of(2027, 1, 10), event(allDay("2027-01-02", "2027-01-03"), weekends).lastDay)
        assertNull(event(allDay("2027-01-02"), weekly(DayOfWeek.SATURDAY)).lastDay)
    }

    @Test
    fun `leaving out one occurrence keeps the others`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY))

        val withoutOne = lesson.withoutOccurrenceOn(day("2027-01-12"))

        assertEquals(listOf("2027-01-05", "2027-01-19"), withoutOne.startsIn("2027-01-01", "2027-01-20"))
    }

    @Test
    fun `an occurrence is left out only on a day one starts on`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY))

        assertFailsWith<IllegalArgumentException> { lesson.withoutOccurrenceOn(day("2027-01-13")) }
        assertFailsWith<IllegalArgumentException> {
            lesson.withoutOccurrenceOn(day("2027-01-12")).withoutOccurrenceOn(day("2027-01-12"))
        }
    }

    @Test
    fun `the last occurrence left cannot be left out`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY, until = "2027-01-12"))
        val once = event(allDay("2027-01-05"))

        assertFailsWith<IllegalArgumentException> {
            lesson.withoutOccurrenceOn(day("2027-01-05")).withoutOccurrenceOn(day("2027-01-12"))
        }
        assertFailsWith<IllegalArgumentException> { once.withoutOccurrenceOn(day("2027-01-05")) }
    }

    @Test
    fun `a day left out stays so only while the changed event still occurs on it`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY)).withoutOccurrenceOn(day("2027-01-12"))

        val renamed = lesson.withDetails(lesson.details.copy(title = "바이올린"))
        val moved = lesson.withDetails(details(allDay("2027-01-06"), weekly(DayOfWeek.WEDNESDAY)))

        assertEquals(setOf(day("2027-01-12")), renamed.excludedDays)
        assertEquals(emptySet(), moved.excludedDays)
    }

    @Test
    fun `an event that stops repeating is on its day again, even when that was left out`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY)).withoutOccurrenceOn(day("2027-01-05"))

        val once = lesson.withDetails(lesson.details.copy(recurrence = null))

        assertEquals(listOf("2027-01-05"), once.startsIn("2027-01-01", "2027-01-31"))
    }

    @Test
    fun `a change that leaves no occurrence is refused`() {
        val lesson = event(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY)).withoutOccurrenceOn(day("2027-01-05"))

        assertFailsWith<IllegalArgumentException> {
            lesson.withDetails(details(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY, until = "2027-01-11")))
        }
    }

    @Test
    fun `a repeating event starts on a day it repeats on, no later than its last`() {
        assertFailsWith<IllegalArgumentException> { details(allDay("2027-01-04"), weekly(DayOfWeek.TUESDAY)) }
        assertFailsWith<IllegalArgumentException> {
            details(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY, until = "2027-01-04"))
        }
    }

    @Test
    fun `an event ends after it starts, an all-day one no earlier than its first day`() {
        assertFailsWith<IllegalArgumentException> { timed("2027-01-05T17:00", "2027-01-05T17:00") }
        assertFailsWith<IllegalArgumentException> { allDay("2027-01-05", "2027-01-04") }
    }

    @Test
    fun `an event neither lasts nor repeats past the last year of four digits`() {
        assertFailsWith<IllegalArgumentException> { details(allDay("2027-01-05", "+10000-01-01"), null) }
        assertFailsWith<IllegalArgumentException> {
            details(allDay("2027-01-05"), weekly(DayOfWeek.TUESDAY, until = "+10000-01-01"))
        }
    }

    private fun event(time: EventTime, recurrence: EventRecurrence? = null) = CalendarEvent(
        id = CalendarEventId("event-1"),
        household = HouseholdId("home"),
        details = details(time, recurrence),
        excludedDays = emptySet(),
        createdBy = UserId("donghoon"),
        createdAt = Instant.EPOCH,
        version = 1,
    )

    private fun details(time: EventTime, recurrence: EventRecurrence?) = CalendarEventDetails(
        title = "피아노",
        time = time,
        place = "",
        memo = "",
        participants = emptySet(),
        access = AccessControl.HOUSEHOLD,
        recurrence = recurrence,
    )

    /** The days the occurrences from [from] to [to] start on. */
    private fun CalendarEvent.startsIn(from: String, to: String): List<String> =
        occurrencesIn(day(from)..day(to)).map { it.time.firstDay.toString() }

    private fun weekly(on: DayOfWeek, until: String? = null) =
        EventRecurrence(RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(on)), until?.let(::day))

    private fun allDay(first: String, last: String = first) = EventTime.AllDay(day(first), day(last))

    private fun timed(start: String, end: String) =
        EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))

    private fun day(text: String): LocalDate = LocalDate.parse(text)
}
