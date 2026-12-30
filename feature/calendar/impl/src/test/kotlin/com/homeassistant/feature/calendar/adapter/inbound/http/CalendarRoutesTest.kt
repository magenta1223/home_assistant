package com.homeassistant.feature.calendar.adapter.inbound.http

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
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarRoutesTest {
    private val events = RecordingEvents()

    @Test
    fun `an event is asked for and answered alike`() = testApplication {
        serveCalendar()

        val response = client.post(ROUTE_EVENTS) { sending(LESSON_MESSAGE) }

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(LESSON, events.details.single())
        assertEquals(json(LESSON_MESSAGE), json(response.bodyAsText()).jsonObject["details"])
    }

    @Test
    fun `every way of repeating is asked for and answered alike`() = testApplication {
        serveCalendar()

        listOf(
            """{"type":"daily","interval":2}""" to RecurrenceSchedule.Daily(2),
            """{"type":"weekly","interval":1,"daysOfWeek":["MONDAY","SUNDAY"]}""" to
                RecurrenceSchedule.Weekly(1, setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY)),
            """{"type":"monthly","interval":1,"dayOfMonth":31}""" to RecurrenceSchedule.Monthly(1, dayOfMonth = 31),
            """{"type":"yearly","interval":1,"month":1,"dayOfMonth":31}""" to
                RecurrenceSchedule.Yearly(1, MonthDay.of(1, 31)),
        ).forEach { (schedule, expected) ->
            val message = """{"title":"정산",""" +
                """"time":{"type":"all-day","firstDay":"2027-01-31","lastDay":"2027-01-31"},""" +
                """"access":{"visibility":"HOUSEHOLD"},"recurrence":{"schedule":$schedule}}"""

            val body = client.post(ROUTE_EVENTS) { sending(message) }.bodyAsText()

            assertEquals(EventRecurrence(expected, until = null), events.details.last().recurrence)
            val recurrence = json(body).jsonObject.getValue("details").jsonObject.getValue("recurrence")
            assertEquals(json(schedule), recurrence.jsonObject["schedule"])
        }
    }

    @Test
    fun `the calendar answers when each occurrence is, with its event`() = testApplication {
        serveCalendar()

        val response = client.get("$ROUTE_OCCURRENCES?from=2027-01-01&to=2027-01-31&participant=seungmin") {
            bearerAuth(API_TOKEN)
        }

        assertEquals(
            OccurrenceSearch(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), UserId("seungmin")),
            events.searches.single(),
        )
        val occurrence = json(response.bodyAsText()).jsonObject.getValue("occurrences").jsonArray.single().jsonObject
        assertEquals(
            json("""{"type":"timed","start":"2027-01-12T17:00","end":"2027-01-12T18:00"}"""),
            occurrence["time"],
        )
        assertEquals(json(LESSON_MESSAGE), occurrence.getValue("event").jsonObject["details"])
    }

    @Test
    fun `a calendar without a period, or with one that is not days, is a bad request`() = testApplication {
        serveCalendar()

        assertEquals(HttpStatusCode.BadRequest, client.get(ROUTE_OCCURRENCES) { bearerAuth(API_TOKEN) }.status)
        assertEquals(
            HttpStatusCode.BadRequest,
            client.get("$ROUTE_OCCURRENCES?from=january&to=2027-01-31") { bearerAuth(API_TOKEN) }.status,
        )
    }

    @Test
    fun `a change and leaving out an occurrence name the version they were decided on`() = testApplication {
        serveCalendar()

        val changed = client.put(EVENT) { sending(LESSON_MESSAGE, ifMatch = "\"$CURRENT_VERSION\"") }
        val excluded = client.delete("$EVENT/occurrences/2027-01-12") {
            bearerAuth(API_TOKEN)
            header(HttpHeaders.IfMatch, "\"$CURRENT_VERSION\"")
        }

        assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.OK), listOf(changed.status, excluded.status))
        assertEquals(LESSON, events.details.single())
        assertEquals(LocalDate.of(2027, 1, 12), events.excluded.single())
    }

    @Test
    fun `a change decided on an older version fails its precondition`() = testApplication {
        serveCalendar()

        val response = client.put(EVENT) { sending(LESSON_MESSAGE, ifMatch = "\"${CURRENT_VERSION - 1}\"") }

        assertEquals(HttpStatusCode.PreconditionFailed, response.status)
    }

    @Test
    fun `a change that names no version, or something else, is refused`() = testApplication {
        serveCalendar()

        assertEquals(428, client.put(EVENT) { sending(LESSON_MESSAGE) }.status.value)
        assertEquals(428, client.delete("$EVENT/occurrences/2027-01-12") { bearerAuth(API_TOKEN) }.status.value)
        assertEquals(HttpStatusCode.BadRequest, client.put(EVENT) { sending(LESSON_MESSAGE, ifMatch = "*") }.status)
        assertTrue(events.details.isEmpty() && events.excluded.isEmpty())
    }

    @Test
    fun `an event the caller cannot see is not found, and one they may not delete is forbidden`() = testApplication {
        serveCalendar()

        assertEquals(HttpStatusCode.NotFound, client.get("$ROUTE_EVENTS/hidden") { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, client.delete(EVENT) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `the calendar can be narrowed to what the caller takes part in`() = testApplication {
        serveCalendar()

        client.get("$ROUTE_OCCURRENCES?from=2027-01-01&to=2027-01-31&participant=me") { bearerAuth(API_TOKEN) }

        assertEquals(OPERATOR, events.searches.single().participant)
    }

    @Test
    fun `an event that cannot be as asked is a bad request`() = testApplication {
        serveCalendar()

        listOf(
            InvalidCalendarEventAccessException("a restricted event must include its requester"),
            ParticipantCannotSeeEventException(UserId("guest")),
            IllegalArgumentException("an event must have an occurrence left"),
        ).forEach { refusal ->
            events.refusal = refusal

            assertEquals(HttpStatusCode.BadRequest, client.post(ROUTE_EVENTS) { sending(LESSON_MESSAGE) }.status)
        }
        val noDate = LESSON_MESSAGE.replace("2027-06-29", "2027-02-30")
        assertEquals(HttpStatusCode.BadRequest, client.post(ROUTE_EVENTS) { sending(noDate) }.status)
    }

    private fun HttpRequestBuilder.sending(message: String, ifMatch: String? = null) {
        bearerAuth(API_TOKEN)
        contentType(ContentType.Application.Json)
        ifMatch?.let { header(HttpHeaders.IfMatch, it) }
        setBody(message)
    }

    private fun json(text: String): JsonElement = JsonSerializer.json.parseToJsonElement(text)

    private fun ApplicationTestBuilder.serveCalendar() {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { calendarRoutes(events) } }
        }
    }

    /**
     * Keeps what it was asked. Every event is of [CURRENT_VERSION] and [LESSON] unless created otherwise; only the
     * event `hidden` cannot be seen, and none may be deleted.
     */
    private class RecordingEvents : CalendarEvents {
        val searches = mutableListOf<OccurrenceSearch>()
        val details = mutableListOf<CalendarEventDetails>()
        val excluded = mutableListOf<LocalDate>()

        /** Why creating an event is refused, or null when it is not. */
        var refusal: RuntimeException? = null

        override fun findOccurrences(requester: UserId, search: OccurrenceSearch): List<EventOccurrence> {
            searches += search
            return listOf(EventOccurrence(event(LESSON), LESSON.time.startingOn(LocalDate.of(2027, 1, 12))))
        }

        override fun find(requester: UserId, id: CalendarEventId): CalendarEvent =
            if (id == CalendarEventId("hidden")) throw CalendarEventNotFoundException(id) else event(LESSON)

        override fun create(requester: UserId, details: CalendarEventDetails): CalendarEvent {
            refusal?.let { throw it }
            this.details += details
            return event(details)
        }

        override fun update(
            requester: UserId,
            id: CalendarEventId,
            expectedVersion: Long,
            details: CalendarEventDetails,
        ): CalendarEvent {
            if (expectedVersion != CURRENT_VERSION) throw CalendarEventChangedConcurrentlyException(id)
            return create(requester, details)
        }

        override fun excludeOccurrence(
            requester: UserId,
            id: CalendarEventId,
            expectedVersion: Long,
            day: LocalDate,
        ): CalendarEvent {
            excluded += day
            return event(LESSON)
        }

        override fun delete(requester: UserId, id: CalendarEventId) = throw PermissionDeniedException()

        override fun findInvitableMembers(requester: UserId) = error("unused")

        private fun event(details: CalendarEventDetails) = CalendarEvent(
            id = CalendarEventId("event-1"),
            household = HouseholdId("home"),
            details = details,
            excludedDays = emptySet(),
            createdBy = OPERATOR,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            version = CURRENT_VERSION,
        )
    }

    private companion object {
        const val API_TOKEN = "test-token"
        const val CURRENT_VERSION = 3L
        const val EVENT = "/api/calendar/events/event-1"
        val OPERATOR = UserId("operator")
        val LESSON = CalendarEventDetails(
            title = "피아노",
            time = EventTime.Timed(LocalDateTime.parse("2027-01-05T17:00"), LocalDateTime.parse("2027-01-05T18:00")),
            place = "음악 학원",
            memo = "악보 챙기기",
            participants = setOf(UserId("seungmin")),
            access = AccessControl.restricted(listOf(OPERATOR, UserId("seungmin"))),
            recurrence = EventRecurrence(
                RecurrenceSchedule.Weekly(interval = 1, daysOfWeek = setOf(DayOfWeek.TUESDAY)),
                until = LocalDate.of(2027, 6, 29),
            ),
        )

        /** [LESSON] as requests and answers carry it. */
        const val LESSON_MESSAGE =
            """{"title":"피아노","time":{"type":"timed","start":"2027-01-05T17:00","end":"2027-01-05T18:00"},""" +
                """"place":"음악 학원","memo":"악보 챙기기","participantIds":["seungmin"],""" +
                """"access":{"visibility":"RESTRICTED","allowedUserIds":["operator","seungmin"]},"recurrence":""" +
                """{"schedule":{"type":"weekly","interval":1,"daysOfWeek":["TUESDAY"]},"until":"2027-06-29"}}"""
    }
}
