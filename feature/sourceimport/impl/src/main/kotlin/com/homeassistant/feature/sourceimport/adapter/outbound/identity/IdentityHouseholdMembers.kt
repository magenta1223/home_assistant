package com.homeassistant.feature.sourceimport.adapter.outbound.identity

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Reads a user's household and who shares it from identity's [households] and [memberships]. */
class IdentityHouseholdMembers(
    private val households: Households,
    private val memberships: HouseholdMemberships,
) : HouseholdMembers {
    override fun findMembersOf(userId: UserId): List<RegisteredUser> = households.membersOf(userId).map { it.user }

    override fun findHouseholdOf(userId: UserId): HouseholdId? = memberships.householdOf(userId)
}
