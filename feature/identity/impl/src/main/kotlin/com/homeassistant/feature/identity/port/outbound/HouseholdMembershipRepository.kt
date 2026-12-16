package com.homeassistant.feature.identity.port.outbound

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** Stores who belongs to which household. */
interface HouseholdMembershipRepository {
    /** The membership of [userId], or null when [userId] is in no household. */
    fun findMembershipOf(userId: UserId): HouseholdMembership?

    /** The members of the household [userId] belongs to with their roles, ordered by name; empty when [userId] is in none. */
    fun findHouseholdMembersOf(userId: UserId): List<HouseholdMember>

    /**
     * Puts the user of [membership] into its household, forming the household when it is new and taking the user out
     * of the household they were in. Returns [membership].
     */
    fun save(membership: HouseholdMembership): HouseholdMembership

    /** Takes [userId] out of [householdId]; someone not in it is left as they are. */
    fun delete(householdId: HouseholdId, userId: UserId)
}

/** [userId] has belonged to [householdId] since [joinedAt], with [role]. */
data class HouseholdMembership(
    val householdId: HouseholdId,
    val userId: UserId,
    val joinedAt: Long,
    val role: HouseholdRole,
)
