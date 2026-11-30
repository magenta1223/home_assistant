package com.homeassistant.adapter.inbound.common

import com.homeassistant.application.port.inbound.household.HouseholdInvitation
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.household.PendingInvitation
import com.homeassistant.domain.household.HouseholdMember
import com.homeassistant.domain.household.HouseholdRole
import com.homeassistant.domain.identity.UserId

/** Households whose members of a user are [members]; a route under test calls nothing else on it. */
class FixedHouseholds(
    private val members: (UserId) -> List<HouseholdMember> = { emptyList() },
) : Households {
    override fun membersOf(userId: UserId): List<HouseholdMember> = members(userId)
    override fun create(userId: UserId): List<HouseholdMember> = error("unused")
    override fun invite(userId: UserId): HouseholdInvitation = error("unused")
    override fun pendingInvitations(userId: UserId): List<PendingInvitation> = error("unused")
    override fun revokeInvitation(userId: UserId, invitationId: String) = error("unused")
    override fun join(userId: UserId, code: String): List<HouseholdMember> = error("unused")
    override fun removeMember(userId: UserId, memberId: UserId) = error("unused")
    override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) = error("unused")
}
