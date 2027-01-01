package com.homeassistant.platform.notification.adapter.outbound.persistence

import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationSchemaTest {
    @Test
    fun `the migrated schema holds the notification tables as they are declared`() {
        val dir = Files.createTempDirectory("notification-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*NOTIFICATION_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val NOTIFICATION_TABLES =
            arrayOf(PushSubscriptionTable, NotificationTable, NotificationOutboxTable, WebPushKeyTable)
    }
}
