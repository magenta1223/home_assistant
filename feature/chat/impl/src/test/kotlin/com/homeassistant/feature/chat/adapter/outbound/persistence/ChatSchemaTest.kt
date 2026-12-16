package com.homeassistant.feature.chat.adapter.outbound.persistence

import com.homeassistant.feature.chat.adapter.outbound.ActiveChatSessionTable
import com.homeassistant.feature.chat.adapter.outbound.ChatSessionTable
import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.v1.migration.jdbc.MigrationUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatSchemaTest {
    @Test
    fun `the migrated schema holds the chat tables as they are declared`() {
        val dir = Files.createTempDirectory("chat-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { MigrationUtils.statementsRequiredForDatabaseMigration(*CHAT_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val CHAT_TABLES = arrayOf(ChatSessionTable, ActiveChatSessionTable)
    }
}
