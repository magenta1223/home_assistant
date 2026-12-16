package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.adapter.outbound.HouseholdInvitationRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.HouseholdMembershipRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.UserRepositoryImpl
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdInvitationRepository
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdMembershipRepository
import com.homeassistant.feature.identity.port.outbound.IssuedInvitation
import com.homeassistant.feature.identity.port.outbound.PasswordHash
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseholdInvitationRepositoryTest {
    @Test
    fun `an invitation is found until it expires and not after it is deleted`() = withInvitations { (memberships, invitations) ->
        memberships.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.MEMBER))
        val invitation = invitation("code-hash", HOME, expiresAt = 100)
        invitations.save(invitation)

        assertEquals(invitation, invitations.findUnexpired("code-hash", now = 99))
        assertNull(invitations.findUnexpired("code-hash", now = 100))
        invitations.deleteByCodeHash("code-hash")
        assertNull(invitations.findUnexpired("code-hash", now = 0))
    }

    @Test
    fun `a household's unexpired invitations are listed newest first with who issued them`() = withInvitations { (memberships, invitations) ->
        memberships.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))
        invitations.save(invitation("old", HOME, expiresAt = 100, invitedBy = DONGHOON.userId).copy(createdAt = 1))
        invitations.save(invitation("new", HOME, expiresAt = 100, invitedBy = DONGHOON.userId).copy(createdAt = 2))
        invitations.save(invitation("expired", HOME, expiresAt = 10, invitedBy = DONGHOON.userId))
        invitations.save(invitation("other", OTHER_HOME, expiresAt = 100, invitedBy = GUEST.userId))

        assertEquals(
            listOf(IssuedInvitation("invitation-new", DONGHOON, 100), IssuedInvitation("invitation-old", DONGHOON, 100)),
            invitations.findPending(HOME, now = 50),
        )
    }

    @Test
    fun `an invitation is deleted only from its own household`() = withInvitations { (_, invitations) ->
        invitations.save(invitation("code-hash", HOME, expiresAt = 100, invitedBy = DONGHOON.userId))

        invitations.delete(OTHER_HOME, "invitation-code-hash")
        assertEquals(1, invitations.findPending(HOME, now = 0).size)

        invitations.delete(HOME, "invitation-code-hash")
        assertTrue(invitations.findPending(HOME, now = 0).isEmpty())
    }

    private fun withInvitations(test: (Pair<HouseholdMembershipRepository, HouseholdInvitationRepository>) -> Unit) {
        val path = Files.createTempFile("household-invitations", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            val users = UserRepositoryImpl(db)
            listOf(DONGHOON, SEUNGMIN, GUEST).forEach { users.save(UserRegistration(it, PasswordHash("hash"))) }
            test(HouseholdMembershipRepositoryImpl(db) to HouseholdInvitationRepositoryImpl(db))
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
