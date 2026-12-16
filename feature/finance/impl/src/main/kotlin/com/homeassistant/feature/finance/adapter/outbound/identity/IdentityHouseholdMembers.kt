package com.homeassistant.feature.finance.adapter.outbound.identity

import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Reads who shares a household with a user from identity's [households]. */
class IdentityHouseholdMembers(private val households: Households) : HouseholdMembers {
    override fun findMembersOf(userId: UserId): List<RegisteredUser> = households.membersOf(userId).map { it.user }
}
