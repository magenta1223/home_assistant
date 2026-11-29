package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.domain.household.HouseholdMember
import com.homeassistant.feature.identity.port.outbound.IssuedInvitation
import com.homeassistant.domain.household.HouseholdRole
import com.homeassistant.domain.household.Permission
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.PasswordHash
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseholdRepositoryTest {
    @Test
    fun `members of a household are found by any member, ordered by name`() = withStores { stores ->
        val households = stores.households
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 1, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 2, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(OTHER_HOME, GUEST.userId, 3, HouseholdRole.MEMBER))

        assertEquals(listOf(DONGHOON, SEUNGMIN), stores.householdMembers.findMembersOf(DONGHOON.userId))
        assertEquals(listOf(GUEST), stores.householdMembers.findMembersOf(GUEST.userId))
        assertEquals(HOME, households.findMembershipOf(SEUNGMIN.userId)?.householdId)
    }

    @Test
    fun `someone in no household has no household and no members`() = withStores { stores ->
        assertNull(stores.households.findMembershipOf(GUEST.userId))
        assertTrue(stores.householdMembers.findMembersOf(GUEST.userId).isEmpty())
    }

    @Test
    fun `a membership is stored with its role`() = withStores { stores ->
        stores.households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))

        assertEquals(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN), stores.households.findMembershipOf(DONGHOON.userId))
    }

    @Test
    fun `saving a membership in another household moves the user`() = withStores { stores ->
        val households = stores.households
        households.save(HouseholdMembership(OTHER_HOME, DONGHOON.userId, 1, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 2, HouseholdRole.MEMBER))

        households.save(HouseholdMembership(HOME, DONGHOON.userId, 3, HouseholdRole.MEMBER))

        assertEquals(listOf(DONGHOON, SEUNGMIN), stores.householdMembers.findMembersOf(DONGHOON.userId))
    }

    @Test
    fun `an invitation is found until it expires and not after it is deleted`() = withStores { stores ->
        val households = stores.households
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.MEMBER))
        val invitation = invitation("code-hash", HOME, expiresAt = 100)
        households.save(invitation)

        assertEquals(invitation, households.findUnexpiredInvitation("code-hash", now = 99))
        assertNull(households.findUnexpiredInvitation("code-hash", now = 100))
        households.deleteInvitationByCodeHash("code-hash")
        assertNull(households.findUnexpiredInvitation("code-hash", now = 0))
    }

    @Test
    fun `a household's unexpired invitations are listed newest first with who issued them`() = withStores { stores ->
        val households = stores.households
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))
        households.save(invitation("old", HOME, expiresAt = 100, invitedBy = DONGHOON.userId).copy(createdAt = 1))
        households.save(invitation("new", HOME, expiresAt = 100, invitedBy = DONGHOON.userId).copy(createdAt = 2))
        households.save(invitation("expired", HOME, expiresAt = 10, invitedBy = DONGHOON.userId))
        households.save(invitation("other", OTHER_HOME, expiresAt = 100, invitedBy = GUEST.userId))

        assertEquals(
            listOf(IssuedInvitation("invitation-new", DONGHOON, 100), IssuedInvitation("invitation-old", DONGHOON, 100)),
            households.findPendingInvitations(HOME, now = 50),
        )
    }

    @Test
    fun `an invitation is deleted only from its own household`() = withStores { stores ->
        val households = stores.households
        households.save(invitation("code-hash", HOME, expiresAt = 100, invitedBy = DONGHOON.userId))

        households.deleteInvitation(OTHER_HOME, "invitation-code-hash")
        assertEquals(1, households.findPendingInvitations(HOME, now = 0).size)

        households.deleteInvitation(HOME, "invitation-code-hash")
        assertTrue(households.findPendingInvitations(HOME, now = 0).isEmpty())
    }

    @Test
    fun `members are read with their roles and a removed member is in no household`() = withStores { stores ->
        val households = stores.households
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 2, HouseholdRole.MEMBER))

        assertEquals(
            listOf(HouseholdMember(DONGHOON, HouseholdRole.ADMIN), HouseholdMember(SEUNGMIN, HouseholdRole.MEMBER)),
            households.findHouseholdMembersOf(SEUNGMIN.userId),
        )

        households.deleteMembership(OTHER_HOME, SEUNGMIN.userId)
        assertEquals(HOME, households.findMembershipOf(SEUNGMIN.userId)?.householdId)
        households.deleteMembership(HOME, SEUNGMIN.userId)
        assertNull(households.findMembershipOf(SEUNGMIN.userId))
        assertEquals(listOf(DONGHOON), stores.householdMembers.findMembersOf(DONGHOON.userId))
    }

    @Test
    fun `a permission is granted only to members whose role grants it`() = withStores { stores ->
        stores.households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))
        stores.households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 2, HouseholdRole.MEMBER))

        assertTrue(stores.permissions.isGranted(DONGHOON.userId, Permission.MANAGE_MEMBERS))
        assertFalse(stores.permissions.isGranted(SEUNGMIN.userId, Permission.MANAGE_MEMBERS))
        assertFalse(stores.permissions.isGranted(GUEST.userId, Permission.VIEW_IMPORT_STATUS))
    }

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("households", ".db")
        try {
            val stores = RepositoryFactory.create(path.toString())
            listOf(DONGHOON, SEUNGMIN, GUEST).forEach { stores.users.save(UserRegistration(it, PasswordHash("hash"))) }
            test(stores)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val HOME = HouseholdId("household-1")
        val OTHER_HOME = HouseholdId("household-2")
        val DONGHOON = RegisteredUser(UserId("member-1"), "김동훈")
        val SEUNGMIN = RegisteredUser(UserId("member-2"), "홍승민")
        val GUEST = RegisteredUser(UserId("member-3"), "Guest")
    }
}
