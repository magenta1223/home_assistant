package com.homeassistant.feature.chat.adapter.outbound.identity

import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.sharedkernel.UserId

/** Reads whether a user is in a household from identity's [memberships]. */
class IdentityHouseholdMembership(private val memberships: HouseholdMemberships) : HouseholdMembership {
    override fun isInHousehold(userId: UserId): Boolean = memberships.householdOf(userId) != null
}
