package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContextGrantsTest {
    @Test
    fun `a user's token stands for the user until it is revoked`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val member = grants.getOrIssueToken(MEMBER)
        val other = grants.getOrIssueToken(OTHER)

        assertEquals(MEMBER, grants.ownerOf(member))
        assertEquals(OTHER, grants.ownerOf(other))
        assertNotEquals(member, other)

        grants.revoke(MEMBER)

        assertNull(grants.ownerOf(member))
        assertEquals(OTHER, grants.ownerOf(other))
    }

    @Test
    fun `a user keeps one token until it is revoked and then gets a new one`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val first = grants.getOrIssueToken(MEMBER)

        assertEquals(first, grants.getOrIssueToken(MEMBER))

        grants.revoke(MEMBER)
        val second = grants.getOrIssueToken(MEMBER)

        assertNotEquals(first, second)
        assertEquals(MEMBER, grants.ownerOf(second))
    }

    @Test
    fun `a token that was never issued stands for no one`() {
        assertNull(ContextGrants(EVERYONE_IN_A_HOUSEHOLD).ownerOf("unknown"))
    }

    @Test
    fun `context is read only by a user who is in a household`() {
        val grants = ContextGrants(HouseholdMembership { it == MEMBER })

        assertTrue(grants.mayReadContext(MEMBER))
        assertFalse(grants.mayReadContext(OTHER))
    }

    private companion object {
        val MEMBER = UserId("member-1")
        val OTHER = UserId("member-2")
    }
}
