package com.homeassistant.domain.access

import com.homeassistant.domain.identity.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccessControlTest {
    private val ownerHousehold = setOf(UserId("owner"), UserId("member-1"))

    @Test
    fun `household access is visible to the owner's household only`() {
        assertTrue(AccessControl.HOUSEHOLD.isVisibleTo(UserId("owner"), ownerHousehold))
        assertTrue(AccessControl.HOUSEHOLD.isVisibleTo(UserId("member-1"), ownerHousehold))
        assertFalse(AccessControl.HOUSEHOLD.isVisibleTo(UserId("member-2"), ownerHousehold))
    }

    @Test
    fun `household access of an owner in no household is visible to no one`() {
        assertFalse(AccessControl.HOUSEHOLD.isVisibleTo(UserId("owner"), emptySet()))
    }

    @Test
    fun `restricted access is visible only to selected users`() {
        val access = AccessControl.restricted(listOf(UserId("member-1"), UserId("member-2")))

        assertTrue(access.isVisibleTo(UserId("member-1"), ownerHousehold))
        assertTrue(access.isVisibleTo(UserId("member-2"), ownerHousehold))
        assertFalse(access.isVisibleTo(UserId("member-3"), ownerHousehold))
        assertFalse(access.isVisibleTo(UserId("owner"), ownerHousehold))
    }

    @Test
    fun `combined evidence uses the intersection of restricted viewers`() {
        val combined = AccessControl.intersection(
            listOf(
                AccessControl.HOUSEHOLD,
                AccessControl.restricted(listOf(UserId("member-1"), UserId("member-2"))),
                AccessControl.restricted(listOf(UserId("member-2"), UserId("member-3"))),
            ),
        )

        assertEquals(setOf("member-2"), combined.allowedUserIds)
    }

    @Test
    fun `disjoint evidence viewers are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            AccessControl.intersection(
                listOf(
                    AccessControl.restricted(listOf(UserId("member-1"))),
                    AccessControl.restricted(listOf(UserId("member-2"))),
                ),
            )
        }
    }
}
