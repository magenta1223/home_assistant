package com.homeassistant.feature.calendar.adapter.outbound.persistence

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.feature.calendar.port.outbound.CalendarEventChangeConflict
import com.homeassistant.feature.calendar.port.outbound.ReminderCandidate
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CalendarEventRepositoryTest {
    private val enqueued = mutableListOf<Notification>()

    @Test
    fun `an event is read back as it was saved`() = withEvents { events ->
        val saved = events.save(
            event("event-1", timed("2027-01-05T17:00", "2027-01-06T00:30"))
                .change {
                    copy(
                        place = "음악 학원",
                        memo = "악보 챙기기",
                        participants = setOf(SEUNGMIN, DONGHOON),
                        access = AccessControl.restricted(listOf(DONGHOON, SEUNGMIN)),
                        recurrence = weeklyOn(DayOfWeek.TUESDAY, until = "2027-02-02"),
                    )
                }
                .copy(excludedDays = setOf(day("2027-01-12"), day("2027-01-19"))),
        )

        assertEquals(1, saved.version)
        assertEquals(saved, events.findVisible(saved.id, viewerOf(SEUNGMIN)))
    }

    @Test
    fun `every way of repeating is read back as it was saved`() = withEvents { events ->
        listOf(
            RecurrenceSchedule.Daily(interval = 2),
            RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)),
            RecurrenceSchedule.Monthly(interval = 1, dayOfMonth = 31),
            RecurrenceSchedule.Yearly(interval = 1, day = MonthDay.of(1, 31)),
        ).forEachIndexed { index, schedule ->
            val recurrence = EventRecurrence(schedule, until = null)
            val saved = events.save(
                event("event-$index", allDay("2027-01-31")).change { copy(recurrence = recurrence) },
            )

            assertEquals(saved, events.findVisible(saved.id, viewerOf(DONGHOON)))
        }
    }

    @Test
    fun `an event shared with the household is found by its members only`() = withEvents { events ->
        val saved = events.save(event("event-1"))

        assertEquals(saved, events.findVisible(saved.id, viewerOf(SEUNGMIN)))
        assertNull(events.findVisible(saved.id, viewerOf(GUEST)))
        assertNull(events.findVisible(saved.id, Viewer(DONGHOON, household = null)))
    }

    @Test
    fun `a restricted event is found only by the members it names`() = withEvents { events ->
        val saved = events.save(event("event-1").change { copy(access = AccessControl.restricted(listOf(DONGHOON))) })

        assertEquals(listOf(saved), events.findVisibleOverlapping(JANUARY, viewerOf(DONGHOON), participant = null))
        assertEquals(emptyList(), events.findVisibleOverlapping(JANUARY, viewerOf(SEUNGMIN), participant = null))
    }

    @Test
    fun `events that share a day with the period are found, the first created first`() = withEvents { events ->
        events.save(event("ends the day before", allDay("2026-12-30", "2026-12-31")))
        val endsOnFirstDay = events.save(event("event-1", allDay("2026-12-30", "2027-01-01")))
        val startsOnLastDay = events.save(
            event("event-2", allDay("2027-01-31", "2027-02-02")).copy(createdAt = CREATED.minusSeconds(1)),
        )
        events.save(event("starts the day after", allDay("2027-02-01")))

        assertEquals(
            listOf(startsOnLastDay, endsOnFirstDay),
            events.findVisibleOverlapping(JANUARY, viewerOf(DONGHOON), participant = null),
        )
    }

    @Test
    fun `a repeating event is found until its last occurrence ends`() = withEvents { events ->
        val endless = events.save(event("event-1", allDay("2026-12-01")).change { copy(recurrence = DAILY) })
        events.save(
            event("event-2", allDay("2026-12-01"))
                .change { copy(recurrence = DAILY.copy(until = day("2026-12-31"))) },
        )
        val lastsIntoJanuary = events.save(
            event("event-3", allDay("2026-12-01", "2026-12-02"))
                .change { copy(recurrence = DAILY.copy(until = day("2026-12-31"))) },
        )

        assertEquals(
            setOf(endless, lastsIntoJanuary),
            events.findVisibleOverlapping(JANUARY, viewerOf(DONGHOON), participant = null).toSet(),
        )
    }

    @Test
    fun `events can be narrowed to those a member takes part in`() = withEvents { events ->
        events.save(event("event-1"))
        val withSeungmin = events.save(event("event-2").change { copy(participants = setOf(SEUNGMIN)) })

        assertEquals(listOf(withSeungmin), events.findVisibleOverlapping(JANUARY, viewerOf(DONGHOON), SEUNGMIN))
    }

    @Test
    fun `saving an event replaces who takes part, who sees it and the days it is left out on`() = withEvents { events ->
        val saved = events.save(
            event("event-1")
                .change { copy(participants = setOf(SEUNGMIN), access = BOTH, recurrence = DAILY) }
                .copy(excludedDays = setOf(day("2027-01-10"))),
        )

        val changed = events.save(
            saved.change { copy(participants = setOf(DONGHOON), access = AccessControl.HOUSEHOLD, recurrence = null) }
                .copy(excludedDays = emptySet()),
        )

        assertEquals(2, changed.version)
        assertEquals(changed, events.findVisible(saved.id, viewerOf(DONGHOON)))
    }

    @Test
    fun `an event changed or deleted since it was read is not saved over`() = withEvents { events ->
        val read = events.save(event("event-1"))
        val changed = events.save(read.change { copy(title = "바이올린") })

        assertFailsWith<CalendarEventChangeConflict> { events.save(read.change { copy(title = "첼로") }) }
        assertEquals(changed, events.findVisible(read.id, viewerOf(DONGHOON)))

        events.delete(read.id)
        assertFailsWith<CalendarEventChangeConflict> { events.save(changed) }
        assertNull(events.findVisible(read.id, viewerOf(DONGHOON)))
    }

    @Test
    fun `an event that does not repeat is a reminder candidate until it was reminded of`() = withEvents { events ->
        val event = events.save(event("event-1", timed("2027-01-05T17:00", "2027-01-05T18:00")))
        val start = LocalDateTime.parse("2027-01-05T17:00")
        val reminder = Notification(DONGHOON, "곧 시작할 일정", "17:00 피아노", "/schedule/calendar")

        assertEquals(listOf(ReminderCandidate(event, remindedStart = null)), events.findReminderCandidates(JANUARY))
        events.saveReminder(event.id, start, listOf(reminder))

        assertEquals(emptyList(), events.findReminderCandidates(JANUARY))
        assertEquals(listOf(reminder), enqueued)
    }

    @Test
    fun `the reminder candidates are the events of every household in the period`() = withEvents { events ->
        val ofHome = events.save(event("event-1"))
        val ofOthers = events.save(event("event-2").copy(household = HouseholdId("others")))
        events.save(event("event-3", allDay("2027-02-01")))

        assertEquals(setOf(ofHome, ofOthers), events.findReminderCandidates(JANUARY).map { it.event }.toSet())
    }

    @Test
    fun `an event moved after it was reminded of is a reminder candidate again`() = withEvents { events ->
        val event = events.save(event("event-1", allDay("2027-01-05")))
        events.saveReminder(event.id, event.details.time.startsAt, emptyList())

        val moved = events.save(event.change { copy(time = allDay("2027-01-06")) })

        assertEquals(
            listOf(ReminderCandidate(moved, remindedStart = LocalDateTime.parse("2027-01-05T00:00"))),
            events.findReminderCandidates(JANUARY),
        )
    }

    @Test
    fun `a repeating event stays a reminder candidate after it was reminded of`() = withEvents { events ->
        val event = events.save(event("event-1").change { copy(recurrence = DAILY) })

        events.saveReminder(event.id, event.details.time.startsAt, emptyList())

        assertEquals(
            listOf(ReminderCandidate(event, event.details.time.startsAt)),
            events.findReminderCandidates(JANUARY),
        )
    }

    private fun event(id: String, time: EventTime = allDay("2027-01-09")) = CalendarEvent(
        id = CalendarEventId(id),
        household = HOME,
        details = CalendarEventDetails(
            title = "피아노",
            time = time,
            place = "",
            memo = "",
            participants = emptySet(),
            access = AccessControl.HOUSEHOLD,
            recurrence = null,
        ),
        excludedDays = emptySet(),
        createdBy = DONGHOON,
        createdAt = CREATED,
        version = 0,
    )

    private fun CalendarEvent.change(change: CalendarEventDetails.() -> CalendarEventDetails) =
        copy(details = details.change())

    private fun timed(start: String, end: String) =
        EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))

    private fun weeklyOn(on: DayOfWeek, until: String) =
        EventRecurrence(RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(on)), day(until))

    /** [userId] viewing events as a member of the household these tests place them in. */
    private fun viewerOf(userId: UserId) = Viewer(userId, HOUSEHOLDS.getValue(userId))

    private fun withEvents(test: (CalendarEventRepositoryImpl) -> Unit) {
        val path = Files.createTempFile("calendar", ".db")
        try {
            test(CalendarEventRepositoryImpl(DatabaseFactory.init(path.toString()), enqueued::addAll))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val CREATED: Instant = Instant.parse("2026-12-01T00:00:00Z")
        val HOME = HouseholdId("home")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val GUEST = UserId("guest")
        val HOUSEHOLDS = mapOf(DONGHOON to HOME, SEUNGMIN to HOME, GUEST to HouseholdId("other"))
        val BOTH = AccessControl.restricted(listOf(SEUNGMIN, DONGHOON))
        val JANUARY = day("2027-01-01")..day("2027-01-31")
        val DAILY = EventRecurrence(RecurrenceSchedule.Daily(interval = 1), until = null)

        fun day(text: String): LocalDate = LocalDate.parse(text)

        fun allDay(first: String, last: String = first) = EventTime.AllDay(day(first), day(last))
    }
}
