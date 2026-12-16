package com.homeassistant.feature.finance.adapter.outbound.persistence

import com.homeassistant.feature.finance.adapter.outbound.FinanceTransactionTable
import com.homeassistant.feature.finance.adapter.outbound.PaymentMethodSettingTable
import com.homeassistant.feature.finance.adapter.outbound.RoutingAccountTable
import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class FinanceSchemaTest {
    @Test
    fun `the migrated schema holds the finance tables as they are declared`() {
        val dir = Files.createTempDirectory("finance-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*FINANCE_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val FINANCE_TABLES = arrayOf(FinanceTransactionTable, PaymentMethodSettingTable, RoutingAccountTable)
    }
}
