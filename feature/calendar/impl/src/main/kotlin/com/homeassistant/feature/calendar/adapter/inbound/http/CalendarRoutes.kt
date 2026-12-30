package com.homeassistant.feature.calendar.adapter.inbound.http

import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventChangedConcurrentlyException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventNotFoundException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEvents
import com.homeassistant.feature.calendar.api.port.inbound.InvalidCalendarEventAccessException
import com.homeassistant.feature.calendar.api.port.inbound.OccurrenceSearch
import com.homeassistant.feature.calendar.api.port.inbound.ParticipantCannotSeeEventException
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DateTimeException
import java.time.LocalDate

internal const val ROUTE_OCCURRENCES = "/api/calendar/occurrences"
internal const val ROUTE_EVENTS = "/api/calendar/events"
internal const val ROUTE_EVENT = "/api/calendar/events/{eventId}"
internal const val ROUTE_EVENT_OCCURRENCE = "/api/calendar/events/{eventId}/occurrences/{day}"

/**
 * Lets the authenticated user see the calendar of their household from one day to another, open, create, change and
 * delete its events they can see, and leave out one occurrence of an event by the day it starts on. A change, and
 * leaving out an occurrence, name the version they were decided on in `If-Match`; they are answered with 412 when the
 * event has another version by now, and with 428 when they name none.
 */
fun Route.calendarRoutes(events: CalendarEvents) {
    get(ROUTE_OCCURRENCES) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            val search = call.request.queryParameters.toOccurrenceSearch(userId)
            val found = withContext(Dispatchers.IO) { events.findOccurrences(userId, search) }
            call.respond(HttpStatusCode.OK, OccurrencesResponse(found.map { it.toResponse() }))
        }
    }
    post(ROUTE_EVENTS) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            val details = call.receive<EventDetailsMessage>().toDetails()
            val created = withContext(Dispatchers.IO) { events.create(userId, details) }
            call.respond(HttpStatusCode.Created, created.toResponse())
        }
    }
    get(ROUTE_EVENT) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            val event = withContext(Dispatchers.IO) { events.find(userId, call.eventId()) }
            call.respond(HttpStatusCode.OK, event.toResponse())
        }
    }
    put(ROUTE_EVENT) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            call.withExpectedVersion { expectedVersion ->
                val details = call.receive<EventDetailsMessage>().toDetails()
                val changed = withContext(Dispatchers.IO) {
                    events.update(userId, call.eventId(), expectedVersion, details)
                }
                call.respond(HttpStatusCode.OK, changed.toResponse())
            }
        }
    }
    delete(ROUTE_EVENT) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            withContext(Dispatchers.IO) { events.delete(userId, call.eventId()) }
            call.respond(HttpStatusCode.NoContent)
        }
    }
    delete(ROUTE_EVENT_OCCURRENCE) {
        val userId = call.authenticatedUserId()
        call.answeringCalendarFailures {
            call.withExpectedVersion { expectedVersion ->
                val day = LocalDate.parse(call.parameters.getOrFail("day"))
                val changed = withContext(Dispatchers.IO) {
                    events.excludeOccurrence(userId, call.eventId(), expectedVersion, day)
                }
                call.respond(HttpStatusCode.OK, changed.toResponse())
            }
        }
    }
}

/** Runs [handle], answering a malformed request and each expected calendar failure with its own status. */
private suspend fun ApplicationCall.answeringCalendarFailures(handle: suspend () -> Unit) {
    try {
        handle()
    } catch (error: CalendarEventNotFoundException) {
        respond(HttpStatusCode.NotFound, mapOf("error" to error.message))
    } catch (_: PermissionDeniedException) {
        respond(HttpStatusCode.Forbidden, mapOf("error" to "only its creator or a household admin may do this"))
    } catch (error: CalendarEventChangedConcurrentlyException) {
        respond(HttpStatusCode.PreconditionFailed, mapOf("error" to error.message))
    } catch (error: InvalidCalendarEventAccessException) {
        respondBadRequest(error)
    } catch (error: ParticipantCannotSeeEventException) {
        respondBadRequest(error)
    } catch (error: BadRequestException) {
        respondBadRequest(error)
    } catch (error: IllegalArgumentException) {
        respondBadRequest(error)
    } catch (error: DateTimeException) {
        respondBadRequest(error)
    }
}

private suspend fun ApplicationCall.respondBadRequest(error: Exception) =
    respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid request")))

private fun ApplicationCall.eventId() = CalendarEventId(parameters.getOrFail("eventId"))

/** Runs [handle] with the event version the request's `If-Match` names, as `"3"`, answering 428 without the header. */
private suspend fun ApplicationCall.withExpectedVersion(handle: suspend (Long) -> Unit) {
    val ifMatch = request.headers[HttpHeaders.IfMatch]
    if (ifMatch == null) {
        respond(PRECONDITION_REQUIRED, mapOf("error" to "If-Match is required"))
        return
    }
    val version = ifMatch.removeSurrounding("\"").toLongOrNull()
    handle(requireNotNull(version) { "If-Match must be an event version in quotes" })
}

/** The search a calendar request describes: the days `from` and `to`, and `me` or a user id as `participant`. */
private fun Parameters.toOccurrenceSearch(requester: UserId) = OccurrenceSearch(
    from = LocalDate.parse(getOrFail("from")),
    to = LocalDate.parse(getOrFail("to")),
    participant = get("participant")?.let { if (it == ME) requester else UserId(it) },
)

/** The participant a caller names themself with. */
private const val ME = "me"

private val PRECONDITION_REQUIRED = HttpStatusCode(value = 428, description = "Precondition Required")
