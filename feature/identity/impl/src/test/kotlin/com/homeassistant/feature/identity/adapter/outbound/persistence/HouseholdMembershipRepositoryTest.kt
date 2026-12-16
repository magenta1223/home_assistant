package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.adapter.outbound.HouseholdMembershipRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.UserRepositoryImpl
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdMembershipRepository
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

class HouseholdMembershipRepositoryTest {
    @Test
    fun `members of a household are found by any member, ordered by name`() = withHouseholds { households ->
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 1, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 2, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(OTHER_HOME, GUEST.userId, 3, HouseholdRole.MEMBER))

        assertEquals(listOf(DONGHOON, SEUNGMIN), households.findHouseholdMembersOf(DONGHOON.userId).map { it.user })
        assertEquals(listOf(GUEST), households.findHouseholdMembersOf(GUEST.userId).map { it.user })
        assertEquals(HOME, households.findMembershipOf(SEUNGMIN.userId)?.householdId)
    }

    @Test
    fun `someone in no household has no household and no members`() = withHouseholds { households ->
        assertNull(households.findMembershipOf(GUEST.userId))
        assertTrue(households.findHouseholdMembersOf(GUEST.userId).map { it.user }.isEmpty())
    }

    @Test
    fun `a membership is stored with its role`() = withHouseholds { households ->
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))

        assertEquals(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN), households.findMembershipOf(DONGHOON.userId))
    }

    @Test
    fun `saving a membership in another household moves the user`() = withHouseholds { households ->
        households.save(HouseholdMembership(OTHER_HOME, DONGHOON.userId, 1, HouseholdRole.MEMBER))
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 2, HouseholdRole.MEMBER))

        households.save(HouseholdMembership(HOME, DONGHOON.userId, 3, HouseholdRole.MEMBER))

        assertEquals(listOf(DONGHOON, SEUNGMIN), households.findHouseholdMembersOf(DONGHOON.userId).map { it.user })
    }

    @Test
    fun `members are read with their roles and a removed member is in no household`() = withHouseholds { households ->
        households.save(HouseholdMembership(HOME, DONGHOON.userId, 1, HouseholdRole.ADMIN))
        households.save(HouseholdMembership(HOME, SEUNGMIN.userId, 2, HouseholdRole.MEMBER))

        assertEquals(
            listOf(HouseholdMember(DONGHOON, HouseholdRole.ADMIN), HouseholdMember(SEUNGMIN, HouseholdRole.MEMBER)),
            households.findHouseholdMembersOf(SEUNGMIN.userId),
        )

        households.delete(OTHER_HOME, SEUNGMIN.userId)
        assertEquals(HOME, households.findMembershipOf(SEUNGMIN.userId)?.householdId)
        households.delete(HOME, SEUNGMIN.userId)
        assertNull(households.findMembershipOf(SEUNGMIN.userId))
        assertEquals(listOf(DONGHOON), households.findHouseholdMembersOf(DONGHOON.userId).map { it.user })
    }

    private fun withHouseholds(test: (HouseholdMembershipRepository) -> Unit) {
        val path = Files.createTempFile("households", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            val users = UserRepositoryImpl(db)
            listOf(DONGHOON, SEUNGMIN, GUEST).forEach { users.save(UserRegistration(it, PasswordHash("hash"))) }
            test(HouseholdMembershipRepositoryImpl(db))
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
