package com.homeassistant.feature.identity.port.outbound

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Stores the invitations to join a household. */
interface HouseholdInvitationRepository {
    /** The invitation whose code hash is [codeHash] and whose expiry is after [now], or null. */
    fun findUnexpired(codeHash: String, now: Long): StoredInvitation?

    /** The invitations of [householdId] whose expiry is after [now], with who issued each, newest first. */
    fun findPending(householdId: HouseholdId, now: Long): List<IssuedInvitation>

    /** Stores [invitation] and returns it. */
    fun save(invitation: StoredInvitation): StoredInvitation

    /** Removes invitation [invitationId] of [householdId]; an unknown one removes nothing. */
    fun delete(householdId: HouseholdId, invitationId: String)

    /** Removes the invitation whose code hash is [codeHash]; an unknown hash removes nothing. */
    fun deleteByCodeHash(codeHash: String)
}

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
