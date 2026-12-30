package com.homeassistant.feature.calendar.usecase

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.feature.calendar.port.outbound.CalendarEventRepository
import com.homeassistant.feature.calendar.port.outbound.HouseholdMembers
import com.homeassistant.feature.calendar.port.outbound.ReminderCandidate
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class RemindUpcomingEventsServiceTest {
    private val events = RemindedEvents()
    private val householdOf = mutableMapOf(DONGHOON to HOME, SEUNGMIN to HOME)

    @Test
    fun `a timed event is reminded of once, from half an hour before it starts`() {
        events.event = event(DENTIST)

        assertEquals(emptyList(), remindedAt("2027-01-09T14:29"))
        assertEquals(
            listOf(
                Notification(DONGHOON, "곧 시작할 일정", "15:00 치과", "/schedule/calendar?event=event-1&day=2027-01-09"),
            ),
            remindedAt("2027-01-09T14:30"),
        )
        assertEquals(emptyList(), remindedAt("2027-01-09T14:31"))
    }

    @Test
    fun `an event that has started is not reminded of any more`() {
        events.event = event(DENTIST)

        assertEquals(emptyList(), remindedAt("2027-01-09T15:00"))
    }

    @Test
    fun `an event just after midnight is reminded of the evening before`() {
        events.event = event(timed("2027-01-10T00:10", "2027-01-10T01:00"))

        assertEquals(1, remindedAt("2027-01-09T23:45").size)
    }

    @Test
    fun `an all-day event is reminded of from 9 AM of its first day until that day ends`() {
        val trip = event(EventTime.AllDay(LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 11)))
        events.event = trip

        assertEquals(emptyList(), remindedAt("2027-01-09T08:59"))
        assertEquals(emptyList(), remindedAt("2027-01-10T09:00"))
        assertEquals(
            listOf(Notification(DONGHOON, "오늘 일정", "치과", "/schedule/calendar?event=event-1&day=2027-01-09")),
            remindedAt("2027-01-09T23:59"),
        )
    }

    @Test
    fun `each occurrence of a repeating event is reminded of, but not one left out`() {
        val daily = EventRecurrence(RecurrenceSchedule.Daily(interval = 1), until = null)
        events.event = event(DENTIST) { copy(recurrence = daily) }.withoutOccurrenceOn(LocalDate.of(2027, 1, 10))

        assertEquals(1, remindedAt("2027-01-09T14:30").size)
        assertEquals(emptyList(), remindedAt("2027-01-10T14:30"))
        assertEquals(1, remindedAt("2027-01-11T14:30").size)
    }

    @Test
    fun `an event moved after it was reminded of is reminded of again at its new time`() {
        events.event = event(DENTIST)
        remindedAt("2027-01-09T14:30")

        events.event = event(timed("2027-01-09T18:00", "2027-01-09T19:00"))

        assertEquals(listOf("18:00 치과"), remindedAt("2027-01-09T17:30").map { it.body })
    }

    @Test
    fun `those who take part are reminded, and not the creator who does not`() {
        events.event = event(DENTIST) { copy(participants = setOf(SEUNGMIN)) }

        assertEquals(listOf(SEUNGMIN), remindedAt("2027-01-09T14:30").map { it.recipient })
    }

    @Test
    fun `someone who left the household is not reminded`() {
        events.event = event(DENTIST) { copy(participants = setOf(DONGHOON, SEUNGMIN)) }
        householdOf.remove(SEUNGMIN)

        assertEquals(listOf(DONGHOON), remindedAt("2027-01-09T14:30").map { it.recipient })
    }

    @Test
    fun `a creator who can no longer see the event is not reminded`() {
        events.event = event(DENTIST) { copy(access = AccessControl.restricted(listOf(SEUNGMIN))) }

        assertEquals(emptyList(), remindedAt("2027-01-09T14:30"))
    }

    /** The notifications left when members are reminded at [time] in Korea. */
    private fun remindedAt(time: String): List<Notification> {
        events.notifications.clear()
        val clock = Clock.fixed(LocalDateTime.parse(time).atZone(ZONE).toInstant(), ZONE)
        RemindUpcomingEventsService(events, Households(householdOf), ZONE, clock).remind()
        return events.notifications.toList()
    }

    private fun event(time: EventTime, change: CalendarEventDetails.() -> CalendarEventDetails = { this }) =
        CalendarEvent(
            id = CalendarEventId("event-1"),
            household = HOME,
            details = CalendarEventDetails(
                title = "치과",
                time = time,
                place = "",
                memo = "",
                participants = emptySet(),
                access = AccessControl.HOUSEHOLD,
                recurrence = null,
            ).change(),
            excludedDays = emptySet(),
            createdBy = DONGHOON,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            version = 1,
        )

    /** Holds one [event], what it was last reminded of, and the notifications left. */
    private class RemindedEvents : CalendarEventRepository {
        lateinit var event: CalendarEvent
        val notifications = mutableListOf<Notification>()
        private var remindedStart: LocalDateTime? = null

        override fun findReminderCandidates(period: ClosedRange<LocalDate>) =
            listOf(ReminderCandidate(event, remindedStart))

        override fun saveReminder(
            id: CalendarEventId,
            occurrenceStart: LocalDateTime,
            notifications: List<Notification>,
        ) {
            remindedStart = occurrenceStart
            this.notifications += notifications
        }

        override fun findVisible(id: CalendarEventId, viewer: Viewer) = error("unused")
        override fun findVisibleOverlapping(period: ClosedRange<LocalDate>, viewer: Viewer, participant: UserId?) =
            error("unused")
        override fun save(event: CalendarEvent) = error("unused")
        override fun delete(id: CalendarEventId) = error("unused")
    }

    private class Households(private val householdOf: Map<UserId, HouseholdId>) : HouseholdMembers {
        override fun findMembersOf(userId: UserId) =
            householdOf.filterValues { it == householdOf[userId] }.keys.map { RegisteredUser(it, it.value) }

        override fun findHouseholdOf(userId: UserId): HouseholdId? = householdOf[userId]
    }

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        val HOME = HouseholdId("home")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val DENTIST = timed("2027-01-09T15:00", "2027-01-09T16:00")

        fun timed(start: String, end: String) =
            EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))
    }
}
