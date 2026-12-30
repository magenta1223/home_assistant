package com.homeassistant.feature.calendar.adapter.outbound.identity

import com.homeassistant.feature.calendar.port.outbound.PermissionPolicy
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.sharedkernel.UserId

/** Asks identity's [memberships] whether a user's household role grants managing every event of the household. */
class IdentityPermissionPolicy(private val memberships: HouseholdMemberships) : PermissionPolicy {
    override fun canManageEvents(userId: UserId): Boolean =
        memberships.isGranted(userId, Permission.MANAGE_CALENDAR_EVENTS)
}
