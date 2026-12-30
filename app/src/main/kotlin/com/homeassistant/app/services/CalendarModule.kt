package com.homeassistant.app.services

import com.homeassistant.feature.calendar.adapter.inbound.scheduler.EventReminderWorker
import com.homeassistant.feature.calendar.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.calendar.adapter.outbound.identity.IdentityPermissionPolicy
import com.homeassistant.feature.calendar.adapter.outbound.persistence.CalendarEventRepositoryImpl
import com.homeassistant.feature.calendar.usecase.CalendarEventsService
import com.homeassistant.feature.calendar.usecase.RemindUpcomingEventsService
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.persistence.SqliteDatabases

/**
 * Assembles the household calendar kept in [db], which reminds members of events through [enqueueNotifications] and
 * tells open pages of changes through [publishLiveUpdate].
 */
internal class CalendarModule(
    db: SqliteDatabases,
    enqueueNotifications: EnqueueNotifications,
    publishLiveUpdate: PublishLiveUpdate,
    households: Households,
    memberships: HouseholdMemberships,
) {
    private val repository = CalendarEventRepositoryImpl(db, enqueueNotifications)
    private val householdMembers = IdentityHouseholdMembers(households, memberships)

    /** Keeps the events of each household's calendar. */
    val events = CalendarEventsService(
        repository,
        householdMembers,
        IdentityPermissionPolicy(memberships),
        publishLiveUpdate,
    )

    /** Reminds of events about to take place in the household's time zone. */
    val runtimes = listOf(
        EventReminderWorker(RemindUpcomingEventsService(repository, householdMembers, HOUSEHOLD_ZONE)),
    )
}
