package com.homeassistant.app.services

import com.homeassistant.feature.calendar.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.calendar.adapter.outbound.identity.IdentityPermissionPolicy
import com.homeassistant.feature.calendar.adapter.outbound.persistence.CalendarEventRepositoryImpl
import com.homeassistant.feature.calendar.usecase.CalendarEventsService
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.persistence.SqliteDatabases

/** Assembles the household calendar kept in [db], which tells open pages of changes through [publishLiveUpdate]. */
internal class CalendarModule(
    db: SqliteDatabases,
    publishLiveUpdate: PublishLiveUpdate,
    households: Households,
    memberships: HouseholdMemberships,
) {
    /** Keeps the events of each household's calendar. */
    val events = CalendarEventsService(
        CalendarEventRepositoryImpl(db),
        IdentityHouseholdMembers(households, memberships),
        IdentityPermissionPolicy(memberships),
        publishLiveUpdate,
    )
}
