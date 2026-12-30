package com.homeassistant.feature.calendar.port.outbound

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Stores calendar events. A read that takes the viewer returns only the events they can see now: those of their
 * household shared with the household or with them.
 */
interface CalendarEventRepository {
    /** The event [id] when [viewer] can see it. */
    fun findVisible(id: CalendarEventId, viewer: Viewer): CalendarEvent?

    /**
     * The events [viewer] can see whose time from the first occurrence to the last shares a day with [period], only
     * those [participant] takes part in when it is given, the first created first. One that repeats may have no
     * occurrence in [period] itself.
     */
    fun findVisibleOverlapping(
        period: ClosedRange<LocalDate>,
        viewer: Viewer,
        participant: UserId?,
    ): List<CalendarEvent>

    /**
     * The events of every household whose time from the first occurrence to the last shares a day with [period], each
     * with what it was last reminded of. One that does not repeat and was reminded of for the time it is now is left
     * out.
     */
    fun findReminderCandidates(period: ClosedRange<LocalDate>): List<ReminderCandidate>

    /**
     * Stores [event] and returns it with its version raised by one: an event of version 0 is added, any other replaces
     * the stored event of that version.
     *
     * @throws CalendarEventChangeConflict when the stored event is no longer of the version it was read as or no
     *   longer exists.
     */
    fun save(event: CalendarEvent): CalendarEvent

    /**
     * Records that the event [id] was reminded of for its occurrence that starts at [occurrenceStart], leaving
     * [notifications] to be pushed in the same transaction.
     */
    fun saveReminder(id: CalendarEventId, occurrenceStart: LocalDateTime, notifications: List<Notification>)

    /** Deletes the event [id]. */
    fun delete(id: CalendarEventId)
}

/** [event], last reminded of for its occurrence that starts at [remindedStart], or for none when that is null. */
data class ReminderCandidate(val event: CalendarEvent, val remindedStart: LocalDateTime?)

/** The event was changed or deleted by someone else since it was read. */
class CalendarEventChangeConflict(id: CalendarEventId) :
    IllegalStateException("event changed since it was read: ${id.value}")
