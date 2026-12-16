package com.homeassistant.feature.sourceimport.adapter.outbound.identity

import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.sourceimport.port.outbound.PermissionPolicy
import com.homeassistant.sharedkernel.UserId

/** Asks identity's [memberships] whether a user's household role grants seeing the household's import status. */
class IdentityPermissionPolicy(private val memberships: HouseholdMemberships) : PermissionPolicy {
    override fun canViewImportStatus(userId: UserId): Boolean =
        memberships.isGranted(userId, Permission.VIEW_IMPORT_STATUS)
}
