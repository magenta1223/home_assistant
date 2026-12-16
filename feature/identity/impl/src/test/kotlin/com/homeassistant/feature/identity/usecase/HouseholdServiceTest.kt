package com.homeassistant.feature.identity.usecase

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.AlreadyInHouseholdException
import com.homeassistant.feature.identity.api.port.inbound.InvalidInvitationException
import com.homeassistant.feature.identity.api.port.inbound.LastAdminException
import com.homeassistant.feature.identity.api.port.inbound.NotAHouseholdMemberException
import com.homeassistant.feature.identity.port.outbound.HouseholdInvitationRepository
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdMembershipRepository
import com.homeassistant.feature.identity.port.outbound.IssuedInvitation
import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseholdServiceTest {
    private var now = 1_000L
    private val memberships = InMemoryMemberships()
    private val service = HouseholdService(memberships, InMemoryInvitations(), RunAtOnce) { now }

    @Test
    fun `someone who creates a household is its admin and invites people who join as members once`() {
        assertEquals(listOf(DONGHOON), service.create(DONGHOON.userId).users())
        val invitation = service.invite(DONGHOON.userId)

        assertEquals(listOf(DONGHOON, SEUNGMIN), service.join(SEUNGMIN.userId, invitation.code).users())
        assertEquals(HouseholdRole.ADMIN, memberships.findMembershipOf(DONGHOON.userId)?.role)
        assertEquals(HouseholdRole.MEMBER, memberships.findMembershipOf(SEUNGMIN.userId)?.role)
        assertEquals(listOf(DONGHOON, SEUNGMIN), service.membersOf(DONGHOON.userId).users())
        assertFailsWith<InvalidInvitationException> { service.join(GUEST.userId, invitation.code) }
    }

    @Test
    fun `only an admin of a household may invite`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertFailsWith<PermissionDeniedException> { service.invite(SEUNGMIN.userId) }
        assertFailsWith<PermissionDeniedException> { service.invite(GUEST.userId) }
    }

    @Test
    fun `someone sharing a household cannot create another, someone alone moves to the new one`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertFailsWith<AlreadyInHouseholdException> { service.create(SEUNGMIN.userId) }
        service.create(GUEST.userId)
        assertEquals(listOf(GUEST), service.create(GUEST.userId).users())
    }

    fun `an admin lists the unused invitations newest first and revokes one`() {
        service.create(DONGHOON.userId)
        val first = service.invite(DONGHOON.userId)
        now += 1
        val second = service.invite(DONGHOON.userId)

        assertEquals(listOf(second.invitationId, first.invitationId), service.pendingInvitations(DONGHOON.userId).map { it.invitationId })
        assertEquals("김동훈", service.pendingInvitations(DONGHOON.userId).first().invitedBy)

        service.revokeInvitation(DONGHOON.userId, first.invitationId)

        assertEquals(listOf(second.invitationId), service.pendingInvitations(DONGHOON.userId).map { it.invitationId })
        assertFailsWith<InvalidInvitationException> { service.join(SEUNGMIN.userId, first.code) }
    }

    @Test
    fun `only an admin sees or revokes the invitations`() {
        service.create(DONGHOON.userId)
        val invitation = service.invite(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertFailsWith<PermissionDeniedException> { service.pendingInvitations(SEUNGMIN.userId) }
        assertFailsWith<PermissionDeniedException> { service.revokeInvitation(SEUNGMIN.userId, invitation.invitationId) }
        assertEquals(listOf(invitation.invitationId), service.pendingInvitations(DONGHOON.userId).map { it.invitationId })
    }

    @Test
    fun `someone is in a household once they create or join one`() {
        assertNull(service.householdOf(DONGHOON.userId))

        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertNotNull(service.householdOf(DONGHOON.userId))
        assertNotNull(service.householdOf(SEUNGMIN.userId))
        assertNull(service.householdOf(GUEST.userId))
    }

    @Test
    fun `a code is valid for a day and may be typed in lower case with spaces around it`() {
        service.create(DONGHOON.userId)
        val invitation = service.invite(DONGHOON.userId)

        assertEquals(Instant.ofEpochMilli(now + Duration.ofDays(1).toMillis()), invitation.expiresAt)
        service.join(SEUNGMIN.userId, "  ${invitation.code.lowercase()} ")
        assertEquals(listOf(DONGHOON, SEUNGMIN), service.membersOf(SEUNGMIN.userId).users())
    }

    @Test
    fun `an expired code is refused`() {
        service.create(DONGHOON.userId)
        val invitation = service.invite(DONGHOON.userId)
        now += Duration.ofDays(1).toMillis()

        assertFailsWith<InvalidInvitationException> { service.join(SEUNGMIN.userId, invitation.code) }
    }

    @Test
    fun `someone alone in a household moves, but someone sharing one is refused`() {
        service.create(GUEST.userId)
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertFailsWith<AlreadyInHouseholdException> { service.join(SEUNGMIN.userId, service.invite(GUEST.userId).code) }
        service.join(GUEST.userId, service.invite(DONGHOON.userId).code)
        assertEquals(listOf(GUEST, DONGHOON, SEUNGMIN), service.membersOf(DONGHOON.userId).users())
    }

    @Test
    fun `an admin removes a member, who is then in no household`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        service.removeMember(DONGHOON.userId, SEUNGMIN.userId)

        assertNull(service.householdOf(SEUNGMIN.userId))
        assertEquals(listOf(DONGHOON), service.membersOf(DONGHOON.userId).users())
    }

    @Test
    fun `an admin promotes a member, and an admin may step down while another admin is left`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        service.changeRole(DONGHOON.userId, SEUNGMIN.userId, HouseholdRole.ADMIN)
        service.changeRole(SEUNGMIN.userId, DONGHOON.userId, HouseholdRole.MEMBER)

        assertEquals(
            listOf(HouseholdMember(DONGHOON, HouseholdRole.MEMBER), HouseholdMember(SEUNGMIN, HouseholdRole.ADMIN)),
            service.membersOf(DONGHOON.userId),
        )
    }

    @Test
    fun `the last admin is neither removed nor demoted`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertFailsWith<LastAdminException> { service.removeMember(DONGHOON.userId, DONGHOON.userId) }
        assertFailsWith<LastAdminException> { service.changeRole(DONGHOON.userId, DONGHOON.userId, HouseholdRole.MEMBER) }
        assertNotNull(service.householdOf(DONGHOON.userId))
    }

    @Test
    fun `only an admin manages members, and only those of their own household`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)
        service.create(GUEST.userId)

        assertFailsWith<PermissionDeniedException> { service.removeMember(SEUNGMIN.userId, DONGHOON.userId) }
        assertFailsWith<PermissionDeniedException> { service.changeRole(SEUNGMIN.userId, SEUNGMIN.userId, HouseholdRole.ADMIN) }
        assertFailsWith<NotAHouseholdMemberException> { service.changeRole(DONGHOON.userId, GUEST.userId, HouseholdRole.MEMBER) }
        service.removeMember(DONGHOON.userId, GUEST.userId)
        assertNotNull(service.householdOf(GUEST.userId))
    }

    @Test
    fun `another feature reads which household someone is in, none when they are in none`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        val household = memberships.findMembershipOf(DONGHOON.userId)?.householdId
        assertEquals(household, service.householdOf(SEUNGMIN.userId))
        assertNull(service.householdOf(GUEST.userId))
    }

    @Test
    fun `a permission is granted only to members whose role grants it`() {
        service.create(DONGHOON.userId)
        service.join(SEUNGMIN.userId, service.invite(DONGHOON.userId).code)

        assertTrue(service.isGranted(DONGHOON.userId, Permission.MANAGE_TODOS))
        assertFalse(service.isGranted(SEUNGMIN.userId, Permission.MANAGE_TODOS))
        assertFalse(service.isGranted(GUEST.userId, Permission.VIEW_IMPORT_STATUS))
    }

    @Test
    fun `someone in no household has no members`() {
        assertTrue(service.membersOf(GUEST.userId).isEmpty())
    }

    private fun List<HouseholdMember>.users() = map { it.user }

    /** Keeps memberships as the storage does: one household per user. */
    private class InMemoryMemberships : HouseholdMembershipRepository {
        private val membership = linkedMapOf<UserId, HouseholdMembership>()

        override fun findMembershipOf(userId: UserId): HouseholdMembership? = membership[userId]

        override fun findHouseholdMembersOf(userId: UserId): List<HouseholdMember> {
            val household = membership[userId]?.householdId ?: return emptyList()
            return membership.values.filter { it.householdId == household }
                .map { HouseholdMember(USERS.getValue(it.userId), it.role) }
                .sortedBy { it.user.displayName }
        }

        override fun save(membership: HouseholdMembership): HouseholdMembership {
            this.membership[membership.userId] = membership
            return membership
        }

        override fun delete(householdId: HouseholdId, userId: UserId) {
            membership.remove(userId)?.takeIf { it.householdId != householdId }?.let { membership[userId] = it }
        }
    }

    /** Keeps invitations as the storage does: by code hash. */
    private class InMemoryInvitations : HouseholdInvitationRepository {
        private val invitations = linkedMapOf<String, StoredInvitation>()

        override fun findUnexpired(codeHash: String, now: Long): StoredInvitation? =
            invitations[codeHash]?.takeIf { it.expiresAt > now }

        override fun findPending(householdId: HouseholdId, now: Long): List<IssuedInvitation> =
            invitations.values
                .filter { it.householdId == householdId && it.expiresAt > now }
                .sortedByDescending { it.createdAt }
                .map { IssuedInvitation(it.invitationId, USERS.getValue(it.invitedBy), it.expiresAt) }

        override fun save(invitation: StoredInvitation): StoredInvitation {
            invitations[invitation.codeHash] = invitation
            return invitation
        }

        override fun delete(householdId: HouseholdId, invitationId: String) {
            invitations.values.removeIf { it.householdId == householdId && it.invitationId == invitationId }
        }

        override fun deleteByCodeHash(codeHash: String) {
            invitations.remove(codeHash)
        }
    }

    private companion object {
        val DONGHOON = RegisteredUser(UserId("member-1"), "김동훈")
        val SEUNGMIN = RegisteredUser(UserId("member-2"), "홍승민")
        val GUEST = RegisteredUser(UserId("member-3"), "Guest")
        val USERS = listOf(DONGHOON, SEUNGMIN, GUEST).associateBy { it.userId }
    }
}

/** Runs each unit of work as it comes; the in-memory repositories have no transaction to join. */
private object RunAtOnce : UnitOfWork {
    override fun <T> execute(work: () -> T): T = work()
}
