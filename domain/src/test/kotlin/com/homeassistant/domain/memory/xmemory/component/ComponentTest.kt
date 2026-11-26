package com.homeassistant.domain.memory.xmemory.component

import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.identity.UserId
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComponentTest {
    private val ab = AccessControl.restricted(listOf(UserId("a"), UserId("b")))

    @Test
    fun `a component is read by whoever can read its source episode`() {
        val component = Component(1, "홍승민은 임신기간 단축근로를 한다", 10, ab, HouseholdId("household-1"))

        val household = setOf(UserId("owner"), UserId("c"))

        assertTrue(component.isVisibleTo(UserId("a"), household))
        assertFalse(component.isVisibleTo(UserId("c"), household))
    }

    @Test
    fun `a component needs a statement and a source episode`() {
        assertFailsWith<IllegalArgumentException> { Component(1, " ", 10, AccessControl.HOUSEHOLD, HouseholdId("household-1")) }
        assertFailsWith<IllegalArgumentException> { Component(1, "fact", 0, AccessControl.HOUSEHOLD, HouseholdId("household-1")) }
    }

    @Test
    fun `an access covers another when every reader of the other can read it`() {
        val a = AccessControl.restricted(listOf(UserId("a")))

        assertTrue(AccessControl.HOUSEHOLD.covers(ab))
        assertTrue(ab.covers(a))
        assertFalse(a.covers(ab))
        assertFalse(ab.covers(AccessControl.HOUSEHOLD))
    }
}
