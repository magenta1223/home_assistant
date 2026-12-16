package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.adapter.outbound.SourceImportJobRecordTable
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceImportJobTable
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceImportJobViewerTable
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceRecordTable
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceRecordViewerTable
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceReferenceTable
import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceImportSchemaTest {
    @Test
    fun `the migrated schema holds the source import tables as they are declared`() {
        val dir = Files.createTempDirectory("sourceimport-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*SOURCE_IMPORT_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val SOURCE_IMPORT_TABLES = arrayOf(
            SourceReferenceTable, SourceRecordTable, SourceRecordViewerTable,
            SourceImportJobTable, SourceImportJobRecordTable, SourceImportJobViewerTable,
        )
    }
}
