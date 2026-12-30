package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RecurrenceTest {
    @Test
    fun `a round closed early or on its day is followed by the next day of the schedule`() {
        val weekly = RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY))

        assertEquals("2026-12-10", nextDue(weekly, due = "2026-12-07", closedOn = "2026-12-05"))
        assertEquals("2026-12-14", nextDue(weekly, due = "2026-12-10", closedOn = "2026-12-10"))
    }

    @Test
    fun `a round closed late is followed by the first day still to come`() {
        val daily = RecurrenceSchedule.Daily(interval = 1)
        val everyThirdDay = RecurrenceSchedule.Daily(interval = 3)

        assertEquals("2026-12-13", nextDue(daily, due = "2026-12-07", closedOn = "2026-12-12"))
        assertEquals("2026-12-13", nextDue(everyThirdDay, due = "2026-12-07", closedOn = "2026-12-12"))
    }

    @Test
    fun `weeks are counted from the one the round was first due in, starting on Monday`() {
        val everyOtherWeek =
            RecurrenceSchedule.Weekly(interval = 2, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY))

        assertEquals("2026-12-13", nextDue(everyOtherWeek, due = "2026-12-07", closedOn = "2026-12-07"))
        assertEquals("2026-12-21", nextDue(everyOtherWeek, due = "2026-12-13", closedOn = "2026-12-13"))
    }

    @Test
    fun `a day a month lacks falls on its last day, and the months after keep the set day`() {
        val monthly = RecurrenceSchedule.Monthly(interval = 1, dayOfMonth = 31)

        assertEquals("2027-02-28", nextDue(monthly, due = "2027-01-31", closedOn = "2027-01-31"))
        assertEquals("2027-03-31", nextDue(monthly, due = "2027-02-28", closedOn = "2027-02-28"))
    }

    @Test
    fun `February 29 comes back in the next leap year`() {
        val yearly = RecurrenceSchedule.Yearly(interval = 1, day = MonthDay.of(2, 29))

        assertEquals("2027-02-28", nextDue(yearly, due = "2026-02-28", closedOn = "2026-02-28"))
        assertEquals("2028-02-29", nextDue(yearly, due = "2027-02-28", closedOn = "2027-02-28"))
    }

    @Test
    fun `rescheduling a round leaves the days after it, of which the next is after the new due day`() {
        val weekly = RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.MONDAY))
        val round = Occurrence(Recurrence.OnSchedule(weekly), originalDue = LocalDate.of(2026, 12, 7))

        val advanced = round.next(due = LocalDate.of(2026, 12, 5), closedOn = LocalDate.of(2026, 12, 5))
        val postponed = round.next(due = LocalDate.of(2026, 12, 15), closedOn = LocalDate.of(2026, 12, 9))

        assertEquals(LocalDate.of(2026, 12, 14), advanced.originalDue)
        assertEquals(LocalDate.of(2026, 12, 21), postponed.originalDue)
    }

    @Test
    fun `after completion the next round is counted from the day this one was closed`() {
        val monthly = Recurrence.AfterCompletion(RecurrenceFrequency.MONTHLY, interval = 3)

        assertEquals("2027-03-12", nextDue(monthly, due = "2026-12-07", closedOn = "2026-12-12"))
        assertEquals("2027-03-01", nextDue(monthly, due = "2026-12-07", closedOn = "2026-12-01"))
    }

    @Test
    fun `a recurrence with no interval is refused`() {
        assertFailsWith<IllegalArgumentException> {
            Recurrence.AfterCompletion(RecurrenceFrequency.DAILY, interval = 0)
        }
    }

    /** The due day after a round that was due on [due], as [schedule] gave it, and closed on [closedOn]. */
    private fun nextDue(schedule: RecurrenceSchedule, due: String, closedOn: String): String =
        nextDue(Recurrence.OnSchedule(schedule), due, closedOn)

    /** The due day after a round that was due on [due], as [recurrence] gave it, and closed on [closedOn]. */
    private fun nextDue(recurrence: Recurrence, due: String, closedOn: String): String {
        val dueDay = LocalDate.parse(due)
        val next = Occurrence(recurrence, originalDue = dueDay).next(dueDay, LocalDate.parse(closedOn))
        return next.originalDue.toString()
    }
}
