package com.homeassistant.feature.memory.xmemory.adapter.outbound.identity

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.memory.xmemory.port.outbound.household.HouseholdMembers
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** Reads which household a user is in from identity's [memberships]. */
class IdentityHouseholdMembers(private val memberships: HouseholdMemberships) : HouseholdMembers {
    override fun findHouseholdOf(userId: UserId): HouseholdId? = memberships.householdOf(userId)
}
