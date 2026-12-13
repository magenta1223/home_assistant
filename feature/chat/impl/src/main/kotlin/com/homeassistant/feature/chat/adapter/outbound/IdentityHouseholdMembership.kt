package com.homeassistant.feature.chat.adapter.outbound

import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.sharedkernel.UserId

/** Reads whether a user is in a household from identity's [membershipCheck]. */
class IdentityHouseholdMembership(private val membershipCheck: HouseholdMembershipCheck) : HouseholdMembership {
    override fun isInHousehold(userId: UserId): Boolean = membershipCheck.isInHousehold(userId)
}
