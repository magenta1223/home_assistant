package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.adapter.outbound.UserSessionRepositoryImpl
import com.homeassistant.feature.identity.port.outbound.StoredSession
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserSessionRepositoryTest {
    @Test
    fun `sessions are found until they expire, and can be deleted`() {
        val path = Files.createTempFile("user-sessions", ".db")
        try {
            val sessions = UserSessionRepositoryImpl(DatabaseFactory.init(path.toString()))
            val live = StoredSession("live", USER, expiresAt = 200)
            assertEquals(live, sessions.save(live))
            sessions.save(StoredSession("expired", USER, expiresAt = 100))

            assertEquals(live, sessions.findUnexpired("live", now = 150))
            assertNull(sessions.findUnexpired("expired", now = 150))
            assertNull(sessions.findUnexpired("unknown", now = 150))

            sessions.deleteExpiredBy(now = 150)
            val renewed = sessions.save(StoredSession("expired", USER, expiresAt = 300))
            sessions.deleteByIdHash("live")

            assertNull(sessions.findUnexpired("live", now = 150))
            assertEquals(renewed, sessions.findUnexpired("expired", now = 150))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val USER = UserId("member-1")
    }
}
