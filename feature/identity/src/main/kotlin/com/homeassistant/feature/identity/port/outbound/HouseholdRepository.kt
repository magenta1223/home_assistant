package com.homeassistant.feature.identity.port.outbound

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Stores who belongs to which household and the invitations to join one. */
interface HouseholdRepository {
    /** The membership of [userId], or null when [userId] is in no household. */
    fun findMembershipOf(userId: UserId): HouseholdMembership?

    /** The members of the household [userId] belongs to with their roles, ordered by name; empty when [userId] is in none. */
    fun findHouseholdMembersOf(userId: UserId): List<HouseholdMember>

    /** The invitation whose code hash is [codeHash] and whose expiry is after [now], or null. */
    fun findUnexpiredInvitation(codeHash: String, now: Long): StoredInvitation?

    /**
     * Puts the user of [membership] into its household, forming the household when it is new and taking the user out
     * of the household they were in. Returns [membership].
     */
    fun save(membership: HouseholdMembership): HouseholdMembership

    /** Takes [userId] out of [householdId]; someone not in it is left as they are. */
    fun deleteMembership(householdId: HouseholdId, userId: UserId)

    /** The invitations of [householdId] whose expiry is after [now], with who issued each, newest first. */
    fun findPendingInvitations(householdId: HouseholdId, now: Long): List<IssuedInvitation>

    /** Stores [invitation] and returns it. */
    fun save(invitation: StoredInvitation): StoredInvitation

    /** Removes invitation [invitationId] of [householdId]; an unknown one removes nothing. */
    fun deleteInvitation(householdId: HouseholdId, invitationId: String)

    /** Removes the invitation whose code hash is [codeHash]; an unknown hash removes nothing. */
    fun deleteInvitationByCodeHash(codeHash: String)
}

/** [userId] has belonged to [householdId] since [joinedAt], with [role]. */
data class HouseholdMembership(
    val householdId: HouseholdId,
    val userId: UserId,
    val joinedAt: Long,
    val role: HouseholdRole,
)

/**
 * Invitation [invitationId] to [householdId] that [invitedBy] issued at [createdAt], stored by the hash of its code so a
 * leaked database cannot be used to join. [invitationId] names it without being secret.
 */
data class StoredInvitation(
    val invitationId: String,
    val codeHash: String,
    val householdId: HouseholdId,
    val invitedBy: UserId,
    val createdAt: Long,
    val expiresAt: Long,
)

/** Invitation [invitationId] that [invitedBy] issued, usable until [expiresAt]. */
data class IssuedInvitation(
    val invitationId: String,
    val invitedBy: RegisteredUser,
    val expiresAt: Long,
)
