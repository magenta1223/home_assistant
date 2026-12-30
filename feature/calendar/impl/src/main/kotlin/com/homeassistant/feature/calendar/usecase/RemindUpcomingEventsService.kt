package com.homeassistant.feature.calendar.usecase

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.collaborator.EventNotifications
import com.homeassistant.feature.calendar.domain.REMINDER_LEAD
import com.homeassistant.feature.calendar.domain.isToBeRemindedOfAt
import com.homeassistant.feature.calendar.port.inbound.RemindUpcomingEvents
import com.homeassistant.feature.calendar.port.outbound.CalendarEventRepository
import com.homeassistant.feature.calendar.port.outbound.HouseholdMembers
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reminds of the occurrences of [events] that start soon by the time in [zone]. Who can still see an event is read from
 * [householdMembers].
 */
class RemindUpcomingEventsService(
    private val events: CalendarEventRepository,
    private val householdMembers: HouseholdMembers,
    private val zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
) : RemindUpcomingEvents {

    override fun remind() {
        val now = LocalDateTime.now(clock.withZone(zone))
        val days = now.toLocalDate()..now.plus(REMINDER_LEAD).toLocalDate()
        events.findReminderCandidates(days).forEach { candidate ->
            candidate.event.occurrencesIn(days)
                .filter { it.time.isToBeRemindedOfAt(now) && it.time.startsAt != candidate.remindedStart }
                .forEach(::remindOf)
        }
    }

    private fun remindOf(occurrence: EventOccurrence) {
        val notifications = recipientsOf(occurrence.event).map { EventNotifications.upcoming(occurrence, it) }
        events.saveReminder(occurrence.event.id, occurrence.time.startsAt, notifications)
    }

    /** Those who take part in [event], or its creator when nobody does, as far as they can see it now. */
    private fun recipientsOf(event: CalendarEvent): List<UserId> =
        event.details.participants.ifEmpty { setOf(event.createdBy) }.filter {
            householdMembers.findHouseholdOf(it) == event.household &&
                event.details.access.isVisibleTo(it, ownerHousehold = memberIdsOf(it))
        }

    private fun memberIdsOf(userId: UserId): Set<UserId> =
        householdMembers.findMembersOf(userId).mapTo(hashSetOf()) { it.userId }
}
