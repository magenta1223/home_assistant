package com.homeassistant.feature.todo.adapter.outbound.persistence

import com.homeassistant.feature.todo.adapter.outbound.TodoAllowedUserTable
import com.homeassistant.feature.todo.adapter.outbound.TodoTable
import com.homeassistant.platform.persistence.DatabaseFactory
import org.jetbrains.exposed.sql.SchemaUtils
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class TodoSchemaTest {
    @Test
    fun `the migrated schema holds the todo tables as they are declared`() {
        val dir = Files.createTempDirectory("todo-schema").toFile()
        try {
            val db = DatabaseFactory.init(dir.resolve("home.sqlite").path)

            assertEquals(emptyList(), db.write { SchemaUtils.statementsRequiredToActualizeScheme(*TODO_TABLES) })
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val TODO_TABLES = arrayOf(TodoTable, TodoAllowedUserTable)
    }
}
