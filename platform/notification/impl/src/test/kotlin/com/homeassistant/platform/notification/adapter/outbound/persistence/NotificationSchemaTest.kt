package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.sql.SchemaUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationSchemaTest {
    @Test
    fun `the migrated schema holds the notification tables as they are declared`() {
        val dir = Files.createTempDirectory("notification-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { SchemaUtils.statementsRequiredToActualizeScheme(*NOTIFICATION_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val NOTIFICATION_TABLES = arrayOf(PushSubscriptionTable, NotificationOutboxTable, WebPushKeyTable)
    }
}
