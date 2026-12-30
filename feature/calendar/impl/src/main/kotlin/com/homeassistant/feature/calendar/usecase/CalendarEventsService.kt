package com.homeassistant.feature.calendar.usecase

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventChangedConcurrentlyException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventNotFoundException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEvents
import com.homeassistant.feature.calendar.api.port.inbound.InvalidCalendarEventAccessException
import com.homeassistant.feature.calendar.api.port.inbound.OccurrenceSearch
import com.homeassistant.feature.calendar.api.port.inbound.ParticipantCannotSeeEventException
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.feature.calendar.port.outbound.CalendarEventChangeConflict
import com.homeassistant.feature.calendar.port.outbound.CalendarEventRepository
import com.homeassistant.feature.calendar.port.outbound.HouseholdMembers
import com.homeassistant.feature.calendar.port.outbound.PermissionPolicy
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserAccessDeniedException
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import java.time.Clock
import java.time.LocalDate

/**
 * Keeps the calendar of each household in [events]. Who is in a household is read from [householdMembers] when asked,
 * and [permissions] tells who may change the access of, or delete, events they did not create. The household's open
 * pages are told through [publishLiveUpdate] that events changed, but not which.
 */
class CalendarEventsService(
    private val events: CalendarEventRepository,
    private val householdMembers: HouseholdMembers,
    private val permissions: PermissionPolicy,
    private val publishLiveUpdate: PublishLiveUpdate,
    private val clock: Clock = Clock.systemUTC(),
) : CalendarEvents {

    override fun findOccurrences(requester: UserId, search: OccurrenceSearch): List<EventOccurrence> {
        val period = search.from..search.to
        return events.findVisibleOverlapping(period, viewerOf(requester), search.participant)
            .flatMap { it.occurrencesIn(period) }
            // An all-day event starts at midnight too, and comes before those that are timed then.
            .sortedWith(compareBy({ it.time.startsAt }, { it.time is EventTime.Timed }))
    }

    override fun find(requester: UserId, id: CalendarEventId): CalendarEvent =
        events.findVisible(id, viewerOf(requester)) ?: throw CalendarEventNotFoundException(id)

    override fun create(requester: UserId, details: CalendarEventDetails): CalendarEvent {
        val household = householdMembers.findHouseholdOf(requester) ?: throw UserAccessDeniedException()
        val members = memberIdsOf(requester)
        requireValidAccess(requester, details.access, members)
        requireCanSee(details.participants, details.access, members)
        val event = CalendarEvent(
            id = CalendarEventId.next(),
            household = household,
            details = details.trimmed(),
            excludedDays = emptySet(),
            createdBy = requester,
            createdAt = clock.instant(),
            version = 0,
        )
        return events.save(event).also { publishLiveUpdate.publish(CALENDAR_EVENTS, members) }
    }

    override fun update(
        requester: UserId,
        id: CalendarEventId,
        expectedVersion: Long,
        details: CalendarEventDetails,
    ): CalendarEvent {
        val current = requireUnchanged(requester, id, expectedVersion)
        val members = memberIdsOf(requester)
        if (details.access == current.details.access) {
            requireCanSee(details.participants - current.details.participants, details.access, members)
        } else {
            requireMayManage(requester, current)
            requireValidAccess(requester, details.access, members)
            requireCanSee(details.participants, details.access, members)
        }
        return saveUnlessChangedMeanwhile(current.withDetails(details.trimmed()))
            .also { publishLiveUpdate.publish(CALENDAR_EVENTS, members) }
    }

    override fun excludeOccurrence(
        requester: UserId,
        id: CalendarEventId,
        expectedVersion: Long,
        day: LocalDate,
    ): CalendarEvent {
        val current = requireUnchanged(requester, id, expectedVersion)
        return saveUnlessChangedMeanwhile(current.withoutOccurrenceOn(day))
            .also { publishLiveUpdate.publish(CALENDAR_EVENTS, memberIdsOf(requester)) }
    }

    override fun delete(requester: UserId, id: CalendarEventId) {
        requireMayManage(requester, find(requester, id))
        events.delete(id)
        publishLiveUpdate.publish(CALENDAR_EVENTS, memberIdsOf(requester))
    }

    override fun findInvitableMembers(requester: UserId): List<RegisteredUser> =
        householdMembers.findMembersOf(requester)

    /** The event [id] as [requester] sees it, still of [expectedVersion]. */
    private fun requireUnchanged(requester: UserId, id: CalendarEventId, expectedVersion: Long): CalendarEvent {
        val current = find(requester, id)
        if (current.version != expectedVersion) throw CalendarEventChangedConcurrentlyException(id)
        return current
    }

    /** Whoever created an event, and those who manage events, may change its access and delete it. */
    private fun requireMayManage(requester: UserId, event: CalendarEvent) {
        if (event.createdBy != requester && !permissions.canManageEvents(requester)) {
            throw PermissionDeniedException()
        }
    }

    /** A restricted event is seen only by members of [requester]'s household, [requester] among them. */
    private fun requireValidAccess(requester: UserId, access: AccessControl, members: Set<UserId>) {
        if (access.visibility == Visibility.HOUSEHOLD) return
        val allowed = access.allowedUserIds.mapTo(hashSetOf(), ::UserId)
        if (requester !in allowed) {
            throw InvalidCalendarEventAccessException("a restricted event must include its requester")
        }
        if (!members.containsAll(allowed)) {
            throw InvalidCalendarEventAccessException("a restricted event may include only household members")
        }
    }

    private fun requireCanSee(participants: Set<UserId>, access: AccessControl, members: Set<UserId>) {
        participants.firstOrNull { it !in members || !access.isVisibleTo(it, members) }
            ?.let { throw ParticipantCannotSeeEventException(it) }
    }

    private fun saveUnlessChangedMeanwhile(event: CalendarEvent): CalendarEvent =
        try {
            events.save(event)
        } catch (_: CalendarEventChangeConflict) {
            throw CalendarEventChangedConcurrentlyException(event.id)
        }

    private fun CalendarEventDetails.trimmed() =
        copy(title = title.trim(), place = place.trim(), memo = memo.trim())

    /** [userId] reading events as a member of the household they are in now. */
    private fun viewerOf(userId: UserId): Viewer = Viewer(userId, householdMembers.findHouseholdOf(userId))

    private fun memberIdsOf(userId: UserId): Set<UserId> =
        householdMembers.findMembersOf(userId).mapTo(hashSetOf(), RegisteredUser::userId)

    private companion object {
        val CALENDAR_EVENTS = LiveUpdateTopic("calendar-events")
    }
}
