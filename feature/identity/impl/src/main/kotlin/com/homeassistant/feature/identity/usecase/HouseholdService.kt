package com.homeassistant.feature.identity.usecase

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.AlreadyInHouseholdException
import com.homeassistant.feature.identity.api.port.inbound.HouseholdInvitation
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.InvalidInvitationException
import com.homeassistant.feature.identity.api.port.inbound.LastAdminException
import com.homeassistant.feature.identity.api.port.inbound.NotAHouseholdMemberException
import com.homeassistant.feature.identity.api.port.inbound.PendingInvitation
import com.homeassistant.feature.identity.collaborator.secretHash
import com.homeassistant.feature.identity.port.outbound.HouseholdInvitationRepository
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdMembershipRepository
import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Lets a person create a household as its admin, its admins invite people with one-time codes kept in [invitations],
 * and people join with them; tells from [memberships] whether someone is in a household, which one, and what their
 * role there grants. Each change that checks the household before writing runs as one [unitOfWork], so a concurrent
 * change can neither reuse a one-time code nor leave a household without an admin.
 */
class HouseholdService(
    private val memberships: HouseholdMembershipRepository,
    private val invitations: HouseholdInvitationRepository,
    private val unitOfWork: UnitOfWork,
    private val clock: () -> Long = System::currentTimeMillis,
) : Households, HouseholdMemberships {

    override fun membersOf(userId: UserId): List<HouseholdMember> = memberships.findHouseholdMembersOf(userId)

    override fun householdOf(userId: UserId): HouseholdId? = memberships.findMembershipOf(userId)?.householdId

    override fun isGranted(userId: UserId, permission: Permission): Boolean =
        memberships.findMembershipOf(userId)?.role?.grants(permission) == true

    override fun create(userId: UserId): List<HouseholdMember> = unitOfWork.execute {
        if (sharesHouseholdWithOthers(userId)) throw AlreadyInHouseholdException()
        val household = HouseholdId("household-${UUID.randomUUID()}")
        memberships.save(HouseholdMembership(household, userId, clock(), HouseholdRole.ADMIN))
        memberships.findHouseholdMembersOf(userId)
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
        invitations.save(invitation)
        return HouseholdInvitation(invitation.invitationId, code, Instant.ofEpochMilli(invitation.expiresAt))
    }

    override fun pendingInvitations(userId: UserId): List<PendingInvitation> {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        return invitations.findPending(household, clock()).map {
            PendingInvitation(it.invitationId, it.invitedBy.displayName, Instant.ofEpochMilli(it.expiresAt))
        }
    }

    override fun revokeInvitation(userId: UserId, invitationId: String) {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        invitations.delete(household, invitationId)
    }

    override fun join(userId: UserId, code: String): List<HouseholdMember> = unitOfWork.execute {
        val codeHash = secretHash(code.trim().uppercase())
        val invitation = invitations.findUnexpired(codeHash, clock()) ?: throw InvalidInvitationException()
        if (sharesHouseholdWithOthers(userId)) throw AlreadyInHouseholdException()
        memberships.save(HouseholdMembership(invitation.householdId, userId, clock(), HouseholdRole.MEMBER))
        invitations.deleteByCodeHash(codeHash)
        memberships.findHouseholdMembersOf(userId)
    }

    override fun removeMember(userId: UserId, memberId: UserId): Unit = unitOfWork.execute {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        val member = memberships.findMembershipOf(memberId)?.takeIf { it.householdId == household }
            ?: return@execute
        requireAnotherAdmin(member)
        memberships.delete(household, memberId)
    }

    override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole): Unit = unitOfWork.execute {
        val household = requirePermission(userId, Permission.MANAGE_MEMBERS).householdId
        val member = memberships.findMembershipOf(memberId)?.takeIf { it.householdId == household }
            ?: throw NotAHouseholdMemberException()
        if (role != HouseholdRole.ADMIN) requireAnotherAdmin(member)
        memberships.save(member.copy(role = role))
    }

    /** Refuses to take [member] out of the admins when no other admin of its household would be left. */
    private fun requireAnotherAdmin(member: HouseholdMembership) {
        if (member.role != HouseholdRole.ADMIN) return
        val admins = memberships.findHouseholdMembersOf(member.userId).count { it.role == HouseholdRole.ADMIN }
        if (admins <= 1) throw LastAdminException()
    }

    /** The membership of [userId] when its role grants [permission]. */
    private fun requirePermission(userId: UserId, permission: Permission): HouseholdMembership =
        memberships.findMembershipOf(userId)?.takeIf { it.role.grants(permission) } ?: throw PermissionDeniedException()

    private fun sharesHouseholdWithOthers(userId: UserId): Boolean = memberships.findHouseholdMembersOf(userId).size > 1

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
