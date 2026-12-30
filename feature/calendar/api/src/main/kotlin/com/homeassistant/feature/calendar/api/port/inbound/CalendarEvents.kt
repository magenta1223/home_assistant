package com.homeassistant.feature.calendar.api.port.inbound

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Lets the members of a household keep events on a shared calendar. A member sees only the events whose access lets
 * them, and an event they cannot see is answered as one that does not exist.
 */
interface CalendarEvents {
    /**
     * The occurrences [requester] can see that match [search], by the day they start on and, on a day, all-day ones
     * first and the others by time.
     */
    fun findOccurrences(requester: UserId, search: OccurrenceSearch): List<EventOccurrence>

    /**
     * The event [id].
     *
     * @throws CalendarEventNotFoundException when [requester] cannot see [id]
     */
    fun find(requester: UserId, id: CalendarEventId): CalendarEvent

    /**
     * Creates an event with [details] in the household of [requester], created by them, and returns it.
     *
     * @throws InvalidCalendarEventAccessException when its access leaves out [requester] or names someone outside
     *   their household
     * @throws ParticipantCannotSeeEventException when a participant could not see it
     */
    fun create(requester: UserId, details: CalendarEventDetails): CalendarEvent

    /**
     * Puts [details] in place of those of the event [id], for every occurrence, and returns it. [expectedVersion] is
     * the [CalendarEvent.version] they were decided on. An occurrence left out stays so when [details] still give one
     * on its day.
     *
     * @throws CalendarEventNotFoundException when [requester] cannot see [id]
     * @throws CalendarEventChangedConcurrentlyException when the event is no longer of [expectedVersion]
     * @throws PermissionDeniedException when [details] change its access and [requester] neither created it nor may
     *   manage the household's events
     * @throws InvalidCalendarEventAccessException when [details] change its access to one that leaves out [requester]
     *   or names someone outside their household
     * @throws ParticipantCannotSeeEventException when [details] add a participant who cannot see it, or change its
     *   access so that a participant cannot
     * @throws IllegalArgumentException when every occurrence [details] give is left out
     */
    fun update(
        requester: UserId,
        id: CalendarEventId,
        expectedVersion: Long,
        details: CalendarEventDetails,
    ): CalendarEvent

    /**
     * Leaves out the one occurrence of the event [id] that starts on [day], and returns the event.
     *
     * @throws CalendarEventNotFoundException when [requester] cannot see [id]
     * @throws CalendarEventChangedConcurrentlyException when the event is no longer of [expectedVersion]
     * @throws IllegalArgumentException when no occurrence starts on [day], or it is the last one left; [delete] is for
     *   that
     */
    fun excludeOccurrence(requester: UserId, id: CalendarEventId, expectedVersion: Long, day: LocalDate): CalendarEvent

    /**
     * Deletes the event [id] with all its occurrences.
     *
     * @throws CalendarEventNotFoundException when [requester] cannot see [id]
     * @throws PermissionDeniedException when [requester] neither created it nor may manage the household's events
     */
    fun delete(requester: UserId, id: CalendarEventId)

    /** The members of [requester]'s household an event can be shared with or name as participants, ordered by name. */
    fun findInvitableMembers(requester: UserId): List<RegisteredUser>
}

/**
 * Which occurrences to find: those on any day from [from] to [to], and only those of events [participant] takes part
 * in when it is given.
 */
data class OccurrenceSearch(val from: LocalDate, val to: LocalDate, val participant: UserId? = null) {
    init {
        require(from <= to) { "a period must not end before it starts" }
        require(ChronoUnit.DAYS.between(from, to) < MAX_DAYS) { "a period must be at most $MAX_DAYS days" }
    }

    private companion object {
        const val MAX_DAYS = 366
    }
}

/** The event does not exist or the requester cannot see it; the two are not told apart. */
class CalendarEventNotFoundException(id: CalendarEventId) : RuntimeException("event not found: ${id.value}")

/** The access asked for an event cannot be given to it. */
class InvalidCalendarEventAccessException(message: String) : RuntimeException(message)

/** The event would have a participant who cannot see it. */
class ParticipantCannotSeeEventException(participant: UserId) :
    RuntimeException("the participant cannot see the event: ${participant.value}")

/** Someone else changed the event between reading and saving it; reading it again shows their change. */
class CalendarEventChangedConcurrentlyException(id: CalendarEventId) :
    RuntimeException("the event was changed meanwhile: ${id.value}")
