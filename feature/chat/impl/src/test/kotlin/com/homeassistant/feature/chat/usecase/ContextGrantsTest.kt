package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContextGrantsTest {
    @Test
    fun `an issued token stands for its user until it is revoked`() {
        val grants = ContextGrants(LIFETIME, EVERYONE_IN_A_HOUSEHOLD, AdjustableClock(NOW))
        val member = grants.issue(MEMBER)
        val other = grants.issue(OTHER)

        assertEquals(MEMBER, grants.ownerOf(member))
        assertEquals(OTHER, grants.ownerOf(other))
        assertNotEquals(member, other)

        grants.revoke(member)

        assertNull(grants.ownerOf(member))
        assertEquals(OTHER, grants.ownerOf(other))
    }

    @Test
    fun `a token stops standing for its user once its lifetime has passed`() {
        val clock = AdjustableClock(NOW)
        val grants = ContextGrants(LIFETIME, EVERYONE_IN_A_HOUSEHOLD, clock)
        val token = grants.issue(MEMBER)

        clock.millis = NOW + LIFETIME.toMillis() - 1
        assertEquals(MEMBER, grants.ownerOf(token))

        clock.millis = NOW + LIFETIME.toMillis()
        assertNull(grants.ownerOf(token))
    }

    @Test
    fun `a token that was never issued stands for no one`() {
        assertNull(ContextGrants(LIFETIME, EVERYONE_IN_A_HOUSEHOLD).ownerOf("unknown"))
    }

    @Test
    fun `context is read only by a user who is in a household`() {
        val grants = ContextGrants(LIFETIME, HouseholdMembership { it == MEMBER })

        assertTrue(grants.mayReadContext(MEMBER))
        assertFalse(grants.mayReadContext(OTHER))
    }

    /** A clock the test moves forward. */
    private class AdjustableClock(var millis: Long) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(millis)
    }

    private companion object {
        val MEMBER = UserId("member-1")
        val OTHER = UserId("member-2")
        val LIFETIME: Duration = Duration.ofMinutes(10)
        const val NOW = 1_000_000L
        val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembership { true }
    }
}
