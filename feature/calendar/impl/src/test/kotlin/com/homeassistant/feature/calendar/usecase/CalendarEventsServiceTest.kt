package com.homeassistant.feature.calendar.usecase

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventChangedConcurrentlyException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventNotFoundException
import com.homeassistant.feature.calendar.api.port.inbound.InvalidCalendarEventAccessException
import com.homeassistant.feature.calendar.api.port.inbound.OccurrenceSearch
import com.homeassistant.feature.calendar.api.port.inbound.ParticipantCannotSeeEventException
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.feature.calendar.port.outbound.CalendarEventChangeConflict
import com.homeassistant.feature.calendar.port.outbound.CalendarEventRepository
import com.homeassistant.feature.calendar.port.outbound.HouseholdMembers
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CalendarEventsServiceTest {
    private val householdOf = mutableMapOf(DONGHOON to HOME, SEUNGMIN to HOME, GUEST to HouseholdId("other"))
    private val events = InMemoryEvents()
    private val toldOfEvents = mutableListOf<Set<UserId>>()
    private val service = CalendarEventsService(
        events,
        Households(householdOf),
        { it == DONGHOON },
        { topic, viewers -> if (topic == LiveUpdateTopic("calendar-events")) toldOfEvents += viewers },
    )

    @Test
    fun `an event is seen by those its access lets see it and answered to others as missing`() {
        val shared = service.create(SEUNGMIN, details("장보기"))
        val secret = service.create(SEUNGMIN, details("선물 사기", access = ONLY_SEUNGMIN))

        assertEquals(listOf(shared, secret), service.findOccurrences(SEUNGMIN, JANUARY).map { it.event })
        assertEquals(listOf(shared), service.findOccurrences(DONGHOON, JANUARY).map { it.event })
        assertFailsWith<CalendarEventNotFoundException> { service.find(DONGHOON, secret.id) }
        assertFailsWith<CalendarEventNotFoundException> { service.find(GUEST, shared.id) }
    }

    @Test
    fun `occurrences come by day, all-day ones first and then by time`() {
        service.create(SEUNGMIN, details("저녁", time = at("2027-01-05T19:00")))
        service.create(SEUNGMIN, details("치과", time = at("2027-01-05T15:00")))
        service.create(SEUNGMIN, details("생신", time = allDay("2027-01-05")))
        service.create(SEUNGMIN, details("피아노", time = at("2027-01-01T17:00"), recurrence = EVERY_FRIDAY))

        val found = service.findOccurrences(DONGHOON, OccurrenceSearch(day("2027-01-01"), day("2027-01-08")))

        assertEquals(listOf("피아노", "생신", "치과", "저녁", "피아노"), found.map { it.event.details.title })
    }

    @Test
    fun `any member who sees an event changes it and leaves out an occurrence`() {
        val event = service.create(SEUNGMIN, details("피아노", allDay("2027-01-01"), recurrence = EVERY_FRIDAY))

        val renamed = service.update(DONGHOON, event.id, event.version, event.details.copy(title = " 바이올린 "))
        val withoutOne = service.excludeOccurrence(DONGHOON, event.id, renamed.version, day("2027-01-08"))

        assertEquals("바이올린", withoutOne.details.title)
        assertEquals(setOf(day("2027-01-08")), service.find(SEUNGMIN, event.id).excludedDays)
    }

    @Test
    fun `an event changed since it was read is not overwritten`() {
        val event = service.create(SEUNGMIN, details("피아노", allDay("2027-01-01"), recurrence = EVERY_FRIDAY))
        service.update(DONGHOON, event.id, event.version, event.details.copy(title = "바이올린"))

        assertFailsWith<CalendarEventChangedConcurrentlyException> {
            service.update(SEUNGMIN, event.id, event.version, event.details.copy(title = "첼로"))
        }
        assertFailsWith<CalendarEventChangedConcurrentlyException> {
            service.excludeOccurrence(SEUNGMIN, event.id, event.version, day("2027-01-08"))
        }
    }

    @Test
    fun `an event deleted between reading and saving it is told of as changed`() {
        val event = service.create(SEUNGMIN, details("장보기"))
        events.beforeSaving = { service.delete(SEUNGMIN, event.id) }

        assertFailsWith<CalendarEventChangedConcurrentlyException> {
            service.update(SEUNGMIN, event.id, event.version, event.details.copy(title = "대청소"))
        }
    }

    @Test
    fun `only the creator or an admin changes who can see an event or deletes it`() {
        val byAdmin = service.create(DONGHOON, details("이사"))
        val byMember = service.create(SEUNGMIN, details("장보기"))

        assertFailsWith<PermissionDeniedException> { service.delete(SEUNGMIN, byAdmin.id) }
        assertFailsWith<PermissionDeniedException> {
            service.update(SEUNGMIN, byAdmin.id, byAdmin.version, byAdmin.details.copy(access = ONLY_SEUNGMIN))
        }
        service.update(DONGHOON, byMember.id, byMember.version, byMember.details.copy(access = BOTH))
        service.delete(SEUNGMIN, byMember.id)

        assertEquals(listOf(byAdmin), service.findOccurrences(SEUNGMIN, JANUARY).map { it.event })
    }

    @Test
    fun `a restricted event includes its requester and only household members`() {
        val onlyOther = AccessControl.restricted(listOf(DONGHOON))
        val withStranger = AccessControl.restricted(listOf(SEUNGMIN, GUEST))

        assertFailsWith<InvalidCalendarEventAccessException> {
            service.create(SEUNGMIN, details("장보기", access = onlyOther))
        }
        assertFailsWith<InvalidCalendarEventAccessException> {
            service.create(SEUNGMIN, details("장보기", access = withStranger))
        }
    }

    @Test
    fun `an admin cannot restrict an event to others only`() {
        val event = service.create(SEUNGMIN, details("장보기"))

        assertFailsWith<InvalidCalendarEventAccessException> {
            service.update(DONGHOON, event.id, event.version, event.details.copy(access = ONLY_SEUNGMIN))
        }
    }

    @Test
    fun `everyone who takes part in an event can see it`() {
        val secret = service.create(SEUNGMIN, details("선물 사기", access = ONLY_SEUNGMIN))
        val shared = service.create(SEUNGMIN, details("장보기", participants = setOf(DONGHOON)))

        assertFailsWith<ParticipantCannotSeeEventException> {
            service.create(SEUNGMIN, details("장보기", participants = setOf(GUEST)))
        }
        assertFailsWith<ParticipantCannotSeeEventException> {
            service.update(SEUNGMIN, secret.id, secret.version, secret.details.copy(participants = setOf(DONGHOON)))
        }
        assertFailsWith<ParticipantCannotSeeEventException> {
            service.update(SEUNGMIN, shared.id, shared.version, shared.details.copy(access = ONLY_SEUNGMIN))
        }
    }

    @Test
    fun `a participant who left the household does not keep the event from being changed`() {
        val event = service.create(SEUNGMIN, details("장보기", participants = setOf(DONGHOON)))
        householdOf.remove(DONGHOON)

        val renamed = service.update(SEUNGMIN, event.id, event.version, event.details.copy(title = "대청소"))

        assertEquals("대청소", renamed.details.title)
    }

    @Test
    fun `a participant who left the household is taken out before who can see the event is changed`() {
        val event = service.create(SEUNGMIN, details("장보기", participants = setOf(DONGHOON)))
        householdOf.remove(DONGHOON)
        val restricted = event.details.copy(access = ONLY_SEUNGMIN)

        assertFailsWith<ParticipantCannotSeeEventException> {
            service.update(SEUNGMIN, event.id, event.version, restricted)
        }
        val changed = service.update(SEUNGMIN, event.id, event.version, restricted.copy(participants = emptySet()))

        assertEquals(ONLY_SEUNGMIN, changed.details.access)
    }

    @Test
    fun `occurrences can be narrowed to those a member takes part in`() {
        service.create(SEUNGMIN, details("장보기"))
        val withDonghoon = service.create(SEUNGMIN, details("치과", participants = setOf(DONGHOON)))

        val found = service.findOccurrences(SEUNGMIN, JANUARY.copy(participant = DONGHOON))

        assertEquals(listOf(withDonghoon), found.map { it.event })
    }

    @Test
    fun `the household's open pages are told of every change`() {
        val event = service.create(SEUNGMIN, details("피아노", allDay("2027-01-01"), recurrence = EVERY_FRIDAY))
        val renamed = service.update(SEUNGMIN, event.id, event.version, event.details.copy(title = "바이올린"))
        service.excludeOccurrence(SEUNGMIN, event.id, renamed.version, day("2027-01-08"))
        service.delete(SEUNGMIN, event.id)

        assertEquals(List(4) { setOf(DONGHOON, SEUNGMIN) }, toldOfEvents)
    }

    @Test
    fun `a period is at most a year long and does not end before it starts`() {
        assertFailsWith<IllegalArgumentException> { OccurrenceSearch(day("2027-01-01"), day("2028-01-02")) }
        assertFailsWith<IllegalArgumentException> { OccurrenceSearch(day("2027-01-02"), day("2027-01-01")) }
    }

    private fun details(
        title: String,
        time: EventTime = allDay("2027-01-09"),
        participants: Set<UserId> = emptySet(),
        access: AccessControl = AccessControl.HOUSEHOLD,
        recurrence: EventRecurrence? = null,
    ) = CalendarEventDetails(title, time, place = "", memo = "", participants, access, recurrence)

    /** Keeps events, showing a viewer those of their household whose access lets them see it. */
    private class InMemoryEvents : CalendarEventRepository {
        private val stored = linkedMapOf<CalendarEventId, CalendarEvent>()

        /** What happens between reading an event and saving it. */
        var beforeSaving: () -> Unit = {}

        override fun findVisible(id: CalendarEventId, viewer: Viewer): CalendarEvent? =
            stored[id]?.takeIf { isVisible(it, viewer) }

        override fun findVisibleOverlapping(
            period: ClosedRange<LocalDate>,
            viewer: Viewer,
            participant: UserId?,
        ): List<CalendarEvent> = stored.values
            .filter { isVisible(it, viewer) && (participant == null || participant in it.details.participants) }

        override fun save(event: CalendarEvent): CalendarEvent {
            beforeSaving()
            if (event.version != 0L && stored[event.id]?.version != event.version) {
                throw CalendarEventChangeConflict(event.id)
            }
            return event.copy(version = event.version + 1).also { stored[it.id] = it }
        }

        override fun findReminderCandidates(period: ClosedRange<LocalDate>) = error("unused")

        override fun saveReminder(
            id: CalendarEventId,
            occurrenceStart: LocalDateTime,
            notifications: List<Notification>,
        ) = error("unused")

        override fun delete(id: CalendarEventId) {
            stored.remove(id)
        }

        private fun isVisible(event: CalendarEvent, viewer: Viewer): Boolean =
            viewer.household == event.household && event.details.access.isVisibleTo(viewer.userId, setOf(viewer.userId))
    }

    /** The households as [householdOf] has them now. */
    private class Households(private val householdOf: Map<UserId, HouseholdId>) : HouseholdMembers {
        override fun findMembersOf(userId: UserId): List<RegisteredUser> {
            val household = householdOf[userId] ?: return emptyList()
            return householdOf.filterValues { it == household }.keys.map { RegisteredUser(it, it.value) }
        }

        override fun findHouseholdOf(userId: UserId): HouseholdId? = householdOf[userId]
    }

    private companion object {
        val HOME = HouseholdId("home")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val GUEST = UserId("guest")
        val ONLY_SEUNGMIN = AccessControl.restricted(listOf(SEUNGMIN))
        val BOTH = AccessControl.restricted(listOf(SEUNGMIN, DONGHOON))
        val JANUARY = OccurrenceSearch(day("2027-01-01"), day("2027-01-31"))
        val EVERY_FRIDAY = EventRecurrence(RecurrenceSchedule.Weekly(1, setOf(DayOfWeek.FRIDAY)), until = null)

        fun day(text: String): LocalDate = LocalDate.parse(text)

        fun allDay(day: String) = EventTime.AllDay(day(day), day(day))

        /** An hour from [start]. */
        fun at(start: String) = LocalDateTime.parse(start).let { EventTime.Timed(it, it.plusHours(1)) }
    }
}
