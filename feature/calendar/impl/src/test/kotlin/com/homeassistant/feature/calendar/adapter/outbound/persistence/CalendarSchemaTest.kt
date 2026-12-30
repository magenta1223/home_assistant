package com.homeassistant.feature.calendar.adapter.outbound.persistence

import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarSchemaTest {
    @Test
    fun `the latest migrations create the schema the tables expect`() {
        val path = Files.createTempFile("calendar-schema", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())

            val missing = db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*CALENDAR_TABLES) }

            assertEquals(emptyList(), missing)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val CALENDAR_TABLES = arrayOf(
            CalendarEventTable,
            CalendarEventParticipantTable,
            CalendarEventAllowedUserTable,
            CalendarEventExcludedDayTable,
        )
    }
}
