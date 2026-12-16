package com.homeassistant.feature.todo.adapter.outbound.identity

import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.todo.port.outbound.PermissionPolicy
import com.homeassistant.sharedkernel.UserId

/** Asks identity's [memberships] whether a user's household role grants managing every todo of the household. */
class IdentityPermissionPolicy(private val memberships: HouseholdMemberships) : PermissionPolicy {
    override fun canManageTodos(userId: UserId): Boolean = memberships.isGranted(userId, Permission.MANAGE_TODOS)
}
