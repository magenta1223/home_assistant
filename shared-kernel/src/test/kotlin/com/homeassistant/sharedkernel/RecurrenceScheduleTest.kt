package com.homeassistant.sharedkernel

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RecurrenceScheduleTest {
    @Test
    fun `a day of the schedule is the first of its own days`() {
        val mondays = RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.MONDAY))

        assertEquals(listOf("2026-12-07", "2026-12-14"), days(mondays, "2026-12-07", origin = "2026-12-07"))
    }

    @Test
    fun `from a later day the intervals are still counted from the origin`() {
        val everyThirdDay = RecurrenceSchedule.Daily(interval = 3)

        assertEquals(listOf("2026-12-13", "2026-12-16"), days(everyThirdDay, "2026-12-11", origin = "2026-12-07"))
    }

    @Test
    fun `weeks are counted from the one the origin is in, starting on Monday`() {
        val everyOtherWeek =
            RecurrenceSchedule.Weekly(interval = 2, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY))

        assertEquals(listOf("2026-12-13", "2026-12-21"), days(everyOtherWeek, "2026-12-08", origin = "2026-12-07"))
    }

    @Test
    fun `a day a month lacks falls on its last day, and the months after keep the set day`() {
        val monthly = RecurrenceSchedule.Monthly(interval = 1, dayOfMonth = 31)

        assertEquals(listOf("2027-02-28", "2027-03-31"), days(monthly, "2027-02-01", origin = "2027-01-31"))
    }

    @Test
    fun `February 29 comes back in the next leap year`() {
        val yearly = RecurrenceSchedule.Yearly(interval = 1, day = MonthDay.of(2, 29))

        assertEquals(listOf("2027-02-28", "2028-02-29"), days(yearly, "2027-01-01", origin = "2026-02-28"))
    }

    @Test
    fun `days before the origin are not asked for`() {
        assertFailsWith<IllegalArgumentException> {
            days(RecurrenceSchedule.Daily(interval = 1), "2026-12-06", origin = "2026-12-07")
        }
    }

    @Test
    fun `a schedule with no interval, no day of the week or a day no month has is refused`() {
        assertFailsWith<IllegalArgumentException> { RecurrenceSchedule.Daily(interval = 0) }
        assertFailsWith<IllegalArgumentException> { RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = emptySet()) }
        assertFailsWith<IllegalArgumentException> { RecurrenceSchedule.Monthly(interval = 1, dayOfMonth = 32) }
    }

    /** The first two days of [schedule] on or after [from]. */
    private fun days(schedule: RecurrenceSchedule, from: String, origin: String): List<String> =
        schedule.daysFrom(LocalDate.parse(from), LocalDate.parse(origin)).take(2).map(LocalDate::toString).toList()
}
