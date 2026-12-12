package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.sql.SchemaUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class XMemorySchemaTest {
    @Test
    fun `the migrated schema holds the xMemory tables as they are declared`() {
        val dir = Files.createTempDirectory("xmemory-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { SchemaUtils.statementsRequiredToActualizeScheme(*XMEMORY_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val XMEMORY_TABLES = arrayOf(
            EpisodeTable, EpisodeEvidenceTable, EpisodeViewerTable, ComponentTable, ComponentExtractionTable,
            EpisodeEmbeddingTable, ComponentEmbeddingTable, GroupTable, GroupMembershipTable, ComponentAssignmentOutboxTable,
            SourceRecordExtractionTable,
        )
    }
}
