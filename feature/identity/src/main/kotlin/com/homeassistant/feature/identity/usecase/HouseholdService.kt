package com.homeassistant.feature.identity.usecase

import com.homeassistant.domain.household.PermissionPolicy
import com.homeassistant.application.port.inbound.identity.PermissionDeniedException
import com.homeassistant.domain.household.HouseholdRole
import com.homeassistant.domain.household.Permission
import com.homeassistant.domain.household.HouseholdMember
import com.homeassistant.application.port.inbound.household.LastAdminException
import com.homeassistant.application.port.inbound.household.NotAHouseholdMemberException
import com.homeassistant.application.port.inbound.household.AlreadyInHouseholdException
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.household.HouseholdInvitation
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.household.InvalidInvitationException
import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.application.port.inbound.household.PendingInvitation
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdRepository
import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Lets a person create a household as its admin, its admins invite people with one-time codes kept in [households],
 * and people join with them; tells whether someone is in a household.
 */
class HouseholdService(
    private val households: HouseholdRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : Households, HouseholdMembershipCheck, PermissionPolicy {

    override fun membersOf(userId: UserId): List<HouseholdMember> = households.findHouseholdMembersOf(userId)

    override fun isInHousehold(userId: UserId): Boolean = households.findMembershipOf(userId) != null

    override fun isGranted(userId: UserId, permission: Permission): Boolean =
        households.findMembershipOf(userId)?.role?.grants(permission) == true

    override fun create(userId: UserId): List<HouseholdMember> {
        if (sharesHouseholdWithOthers(userId)) throw AlreadyInHouseholdException()
        val household = HouseholdId("household-${UUID.randomUUID()}")
        households.save(HouseholdMembership(household, userId, clock(), HouseholdRole.ADMIN))
        return households.findHouseholdMembersOf(userId)
    }

    override fun invite(userId: UserId): HouseholdInvitation {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        val code = newCode()
        val now = clock()
        val invitation = StoredInvitation(
            invitationId = "invitation-${UUID.randomUUID()}",
            codeHash = secretHash(code),
            householdId = household,
            invitedBy = userId,
            createdAt = now,
            expiresAt = now + INVITATION_LIFETIME.toMillis(),
        )
        households.save(invitation)
        return HouseholdInvitation(invitation.invitationId, code, Instant.ofEpochMilli(invitation.expiresAt))
    }

    override fun pendingInvitations(userId: UserId): List<PendingInvitation> {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        return households.findPendingInvitations(household, clock()).map {
            PendingInvitation(it.invitationId, it.invitedBy.displayName, Instant.ofEpochMilli(it.expiresAt))
        }
    }

    override fun revokeInvitation(userId: UserId, invitationId: String) {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        households.deleteInvitation(household, invitationId)
    }

    override fun join(userId: UserId, code: String): List<HouseholdMember> {
        val codeHash = secretHash(code.trim().uppercase())
        val invitation = households.findUnexpiredInvitation(codeHash, clock()) ?: throw InvalidInvitationException()
        if (sharesHouseholdWithOthers(userId)) throw AlreadyInHouseholdException()
        households.save(HouseholdMembership(invitation.householdId, userId, clock(), HouseholdRole.MEMBER))
        households.deleteInvitationByCodeHash(codeHash)
        return households.findHouseholdMembersOf(userId)
    }

    override fun removeMember(userId: UserId, memberId: UserId) {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        val member = households.findMembershipOf(memberId)?.takeIf { it.householdId == household } ?: return
        requireAnotherAdmin(member)
        households.deleteMembership(household, memberId)
    }

    override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        val member = households.findMembershipOf(memberId)?.takeIf { it.householdId == household }
            ?: throw NotAHouseholdMemberException()
        if (role != HouseholdRole.ADMIN) requireAnotherAdmin(member)
        households.save(member.copy(role = role))
    }

    /** Refuses to take [member] out of the admins when no other admin of its household would be left. */
    private fun requireAnotherAdmin(member: HouseholdMembership) {
        if (member.role != HouseholdRole.ADMIN) return
        val admins = households.findHouseholdMembersOf(member.userId).count { it.role == HouseholdRole.ADMIN }
        if (admins <= 1) throw LastAdminException()
    }

    /** The membership of [userId] when its role grants [permission]. */
    private fun requirePermission(userId: UserId, permission: Permission): HouseholdMembership =
        households.findMembershipOf(userId)?.takeIf { it.role.grants(permission) } ?: throw PermissionDeniedException()

    private fun sharesHouseholdWithOthers(userId: UserId): Boolean = households.findHouseholdMembersOf(userId).size > 1

    /** A code short enough to type on a phone, without letters that look like digits. */
    private fun newCode(): String {
        val random = SecureRandom()
        return (1..CODE_LENGTH).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")
    }

    private companion object {
        val INVITATION_LIFETIME: Duration = Duration.ofDays(1)
        const val CODE_LENGTH = 8
        const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}
