package com.homeassistant.feature.identity.api.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HouseholdRoleTest {
    @Test
    fun `only an admin is granted the household permissions`() {
        Permission.entries.forEach { permission ->
            assertTrue(HouseholdRole.ADMIN.grants(permission))
            assertFalse(HouseholdRole.MEMBER.grants(permission))
        }
    }
}
