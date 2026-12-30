package com.homeassistant.feature.calendar.adapter.inbound.mcp

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventChangedConcurrentlyException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventNotFoundException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEvents
import com.homeassistant.feature.calendar.api.port.inbound.InvalidCalendarEventAccessException
import com.homeassistant.feature.calendar.api.port.inbound.OccurrenceSearch
import com.homeassistant.feature.calendar.api.port.inbound.ParticipantCannotSeeEventException
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarMcpToolsTest {
    private val events = OneLesson()

    @Test
    fun `find_events lists each time in the period with what the user may need to know of it`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        val result = callTool("find_events", """{"from":"2027-01-12","to":"2027-01-12","participant":"me"}""")

        assertEquals(OccurrenceSearch(day("2027-01-12"), day("2027-01-12"), OWNER), events.searches.single())
        assertEquals(
            """
            1 found.
            - event-1 | 피아노 | TUESDAY 2027-01-12T17:00 to 2027-01-12T18:00 | 음악 학원 | 동훈, 승민 | """.trimIndent() +
                "repeats FREQ=WEEKLY;INTERVAL=1;BYDAY=TU from 2027-01-05 until 2027-06-29 | 악보 챙기기 / 물 | version 3",
            result.text(),
        )
    }

    @Test
    fun `create_event adds what the user asked for`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        callTool(
            "create_event",
            """{"title":"여행","start":"2027-02-05","end":"2027-02-07","visibility":"동훈, 승민",""" +
                """"participants":"me, 승민","repeat":"FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=5"}""",
        )

        assertEquals(
            CalendarEventDetails(
                title = "여행",
                time = EventTime.AllDay(day("2027-02-05"), day("2027-02-07")),
                place = "",
                memo = "",
                participants = setOf(OWNER, PARTNER),
                access = AccessControl.restricted(listOf(OWNER, PARTNER)),
                recurrence = EventRecurrence(RecurrenceSchedule.Yearly(1, MonthDay.of(2, 5)), until = null),
            ),
            events.saved.single(),
        )
    }

    @Test
    fun `create_event without visibility asks the agent to ask the user`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        val result = callTool(
            "create_event",
            """{"title":"치과","start":"2027-01-09T15:00","end":"2027-01-09T16:00"}""",
        )

        assertEquals(true, result.isToolError())
        assertTrue(result.text().contains("ask the user"))
        assertTrue(events.saved.isEmpty())
    }

    @Test
    fun `update_event changes what is named and keeps the rest`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        callTool(
            "update_event",
            """{"id":"event-1","version":"3","start":"2027-01-05T18:00","end":"2027-01-05T19:00","memo":"none"}""",
        )

        assertEquals(
            LESSON.copy(time = timed("2027-01-05T18:00", "2027-01-05T19:00"), memo = ""),
            events.saved.single(),
        )
    }

    @Test
    fun `update_event changes how an event repeats, until when, or ends it`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }
        val everyOtherWeek = RecurrenceSchedule.Weekly(interval = 2, daysOfWeek = setOf(DayOfWeek.TUESDAY))

        listOf(
            """"repeat":"FREQ=WEEKLY;INTERVAL=2;BYDAY=TU"""" to EventRecurrence(everyOtherWeek, day("2027-06-29")),
            """"repeat_until":"2027-03-30"""" to EventRecurrence(EVERY_TUESDAY, day("2027-03-30")),
            """"repeat_until":"none"""" to EventRecurrence(EVERY_TUESDAY, until = null),
            """"repeat":"none"""" to null,
        ).forEach { (change, recurrence) ->
            callTool("update_event", """{"id":"event-1","version":"3",$change}""")

            assertEquals(LESSON.copy(recurrence = recurrence), events.saved.last())
        }
    }

    @Test
    fun `update_event is refused with half a time, an end without repeating, or nothing to change`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        listOf(
            """"start":"2027-01-05T18:00"""",
            """"repeat":"none","repeat_until":"2027-03-30"""",
            """"title":"피아노"""",
        ).forEach { change ->
            assertEquals(true, callTool("update_event", """{"id":"event-1","version":"3",$change}""").isToolError())
        }
        assertTrue(events.saved.isEmpty())
    }

    @Test
    fun `update_event replaces those who take part, or leaves nobody`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        listOf("승민" to setOf(PARTNER), "none" to emptySet()).forEach { (names, participants) ->
            callTool("update_event", """{"id":"event-1","version":"3","participants":"$names"}""")

            assertEquals(LESSON.copy(participants = participants), events.saved.last())
        }
    }

    @Test
    fun `a day that is not written as one is refused`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        val result = callTool("find_events", """{"from":"내일","to":"2027-01-12"}""")

        assertEquals(true, result.isToolError())
        assertTrue(result.text().contains("YYYY-MM-DD"))
    }

    @Test
    fun `the agent is told why the calendar refuses an event`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        listOf(
            CalendarEventNotFoundException(CalendarEventId("event-1")),
            InvalidCalendarEventAccessException("a restricted event must include its requester"),
            ParticipantCannotSeeEventException(PARTNER),
        ).forEach { refusal ->
            events.refusal = refusal

            val result = callTool("update_event", """{"id":"event-1","version":"3","title":"바이올린"}""")

            assertEquals(true, result.isToolError())
            assertTrue(result.text().contains(refusal.message.orEmpty()))
        }
    }

    @Test
    fun `update_event tells the agent when the event was changed since`() = testApplication {
        application { serveContextTools(OWNER, CalendarMcpTools(events)) }

        val result = callTool("update_event", """{"id":"event-1","version":"2","title":"바이올린"}""")

        assertEquals(true, result.isToolError())
        assertTrue(result.text().contains("changed meanwhile"))
    }

    /** Holds [LESSON] as version 3 and keeps what it was asked. */
    private class OneLesson : CalendarEvents {
        val searches = mutableListOf<OccurrenceSearch>()
        val saved = mutableListOf<CalendarEventDetails>()

        /** Why updating an event is refused, or null when it is not. */
        var refusal: RuntimeException? = null

        override fun findOccurrences(requester: UserId, search: OccurrenceSearch): List<EventOccurrence> {
            searches += search
            return event(LESSON).occurrencesIn(search.from..search.to)
        }

        override fun find(requester: UserId, id: CalendarEventId): CalendarEvent = event(LESSON)

        override fun create(requester: UserId, details: CalendarEventDetails): CalendarEvent {
            saved += details
            return event(details)
        }

        override fun update(
            requester: UserId,
            id: CalendarEventId,
            expectedVersion: Long,
            details: CalendarEventDetails,
        ): CalendarEvent {
            refusal?.let { throw it }
            if (expectedVersion != 3L) throw CalendarEventChangedConcurrentlyException(id)
            return create(requester, details)
        }

        override fun excludeOccurrence(requester: UserId, id: CalendarEventId, expectedVersion: Long, day: LocalDate) =
            error("unused")

        override fun delete(requester: UserId, id: CalendarEventId) = error("unused")

        override fun findInvitableMembers(requester: UserId) =
            listOf(RegisteredUser(OWNER, "동훈"), RegisteredUser(PARTNER, "승민"))

        private fun event(details: CalendarEventDetails) = CalendarEvent(
            id = CalendarEventId("event-1"),
            household = HouseholdId("home"),
            details = details,
            excludedDays = emptySet(),
            createdBy = OWNER,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            version = 3,
        )
    }

    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val EVERY_TUESDAY = RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.TUESDAY))
        val LESSON = CalendarEventDetails(
            title = "피아노",
            time = timed("2027-01-05T17:00", "2027-01-05T18:00"),
            place = "음악 학원",
            memo = "악보 챙기기\n물",
            participants = setOf(OWNER, PARTNER),
            access = AccessControl.HOUSEHOLD,
            recurrence = EventRecurrence(EVERY_TUESDAY, until = day("2027-06-29")),
        )

        fun day(text: String): LocalDate = LocalDate.parse(text)

        fun timed(start: String, end: String) =
            EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))
    }
}
