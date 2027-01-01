package com.homeassistant.platform.notification.adapter.outbound.liveupdate

import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LiveNotificationChangeSignalTest {
    private val published = mutableListOf<Pair<String, Set<UserId>>>()

    @Test
    fun `pages are told only once the notifications they will read are committed`() = withDatabase { db ->
        db.write {
            signalOver(db).tellAfterCommit(RECIPIENTS)
            assertEquals(emptyList(), published)
        }

        assertEquals(listOf("notifications" to RECIPIENTS), published)
    }

    @Test
    fun `pages are not told of notifications whose change was rolled back`() = withDatabase { db ->
        assertFailsWith<IllegalStateException> {
            db.write {
                signalOver(db).tellAfterCommit(RECIPIENTS)
                error("the change failed")
            }
        }

        assertEquals(emptyList(), published)
    }

    private fun signalOver(db: SqliteDatabases) =
        LiveNotificationChangeSignal(db) { topic, viewers -> published += topic.name to viewers }

    private fun withDatabase(test: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("notification-change-signal", ".db")
        try {
            test(DatabaseFactory.init(path.toString()))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val RECIPIENTS = setOf(UserId("donghoon"))
    }
}
