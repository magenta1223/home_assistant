package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.adapter.outbound.HouseholdInvitationTable
import com.homeassistant.feature.identity.adapter.outbound.HouseholdMemberTable
import com.homeassistant.feature.identity.adapter.outbound.HouseholdTable
import com.homeassistant.feature.identity.adapter.outbound.UserCredentialTable
import com.homeassistant.feature.identity.adapter.outbound.UserSessionTable
import com.homeassistant.feature.identity.adapter.outbound.UserTable
import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class IdentitySchemaTest {
    @Test
    fun `the migrated schema holds the identity tables as they are declared`() {
        val dir = Files.createTempDirectory("identity-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*IDENTITY_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val IDENTITY_TABLES = arrayOf(
            UserTable,
            UserCredentialTable,
            UserSessionTable,
            HouseholdTable,
            HouseholdMemberTable,
            HouseholdInvitationTable,
        )
    }
}
