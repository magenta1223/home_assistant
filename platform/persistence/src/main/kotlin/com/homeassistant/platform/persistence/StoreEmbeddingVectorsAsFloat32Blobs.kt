package com.homeassistant.platform.persistence

import org.flywaydb.core.api.MigrationVersion
import org.flywaydb.core.api.migration.Context
import org.flywaydb.core.api.migration.JavaMigration
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet

/**
 * Migration 16: stores every embedding vector as little-endian float32 bytes instead of a JSON number array. SQLite
 * cannot change a column's type, so the three tables that hold a vector are rebuilt with a BLOB column, keeping every
 * row, the other constraints, the indexes, the foreign keys that point at them and the Group id sequence. The plain
 * `jdbc:sqlite:` URL in [SchemaMigration] leaves foreign keys off, so a referenced table can be dropped and the
 * references then resolve to the renamed table. Rows are converted one at a time; each JSON number is rounded straight
 * to the nearest float32, and text that does not parse as a number fails the migration, which then rolls back whole.
 */
internal class StoreEmbeddingVectorsAsFloat32Blobs : JavaMigration {
    override fun getVersion(): MigrationVersion = MigrationVersion.fromVersion("16")
    override fun getDescription(): String = "store embedding vectors as float32 blobs"
    override fun getChecksum(): Int? = null
    override fun canExecuteInTransaction(): Boolean = true

    override fun migrate(context: Context) {
        val connection = context.connection
        connection.rebuild(
            table = "component_embeddings",
            create = "CREATE TABLE component_embeddings_new (cache_key TEXT NOT NULL PRIMARY KEY, " +
                "component_id INT NOT NULL, version TEXT NOT NULL, model TEXT NOT NULL, input_format TEXT NOT NULL, " +
                "vector BLOB NOT NULL, " +
                "CONSTRAINT fk_component_embeddings_component_id__id FOREIGN KEY (component_id) " +
                "REFERENCES components(id) ON DELETE RESTRICT ON UPDATE RESTRICT, " +
                "CONSTRAINT chk_component_embeddings_signed_integer_component_id " +
                "CHECK (component_id BETWEEN -2147483648 AND 2147483647))",
            keptColumns = listOf("cache_key", "component_id", "version", "model", "input_format"),
            vectorColumn = "vector",
        )
        connection.rebuild(
            table = "episode_embeddings",
            create = "CREATE TABLE episode_embeddings_new (cache_key TEXT NOT NULL PRIMARY KEY, " +
                "episode_id INT NOT NULL, content_hash TEXT NOT NULL, model TEXT NOT NULL, " +
                "input_format TEXT NOT NULL, " +
                "vector BLOB NOT NULL, CONSTRAINT fk_episode_embeddings_episode_id__id FOREIGN KEY (episode_id) " +
                "REFERENCES episodes(id) ON DELETE RESTRICT ON UPDATE RESTRICT, " +
                "CONSTRAINT chk_episode_embeddings_signed_integer_episode_id " +
                "CHECK (episode_id BETWEEN -2147483648 AND 2147483647))",
            keptColumns = listOf("cache_key", "episode_id", "content_hash", "model", "input_format"),
            vectorColumn = "vector",
        )
        connection.rebuild(
            table = "component_groups",
            create = "CREATE TABLE component_groups_new (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "household_id TEXT NOT NULL, revision BIGINT NOT NULL, centroid BLOB NOT NULL, " +
                "CONSTRAINT chk_component_groups_signed_integer_id CHECK (id BETWEEN -2147483648 AND 2147483647))",
            keptColumns = listOf("id", "household_id", "revision"),
            vectorColumn = "centroid",
        )
        connection.execute("CREATE INDEX component_groups_household_id ON component_groups (household_id)")
    }

    /**
     * Replaces [table] with the table [create] makes under the name `<table>_new`: copies [keptColumns] as they are
     * and [vectorColumn] as float32 bytes, carries the AUTOINCREMENT sequence over (nothing for a table without one),
     * then drops [table] and renames the new one to it. Dropping a table drops its indexes, so the caller creates them
     * again.
     */
    private fun Connection.rebuild(table: String, create: String, keptColumns: List<String>, vectorColumn: String) {
        val replacement = "${table}_new"
        val columns = keptColumns + vectorColumn
        execute(create)
        val names = columns.joinToString()
        prepareStatement("INSERT INTO $replacement ($names) VALUES (${columns.joinToString { "?" }})").use { insert ->
            createStatement().use { select ->
                copyRows(select.executeQuery("SELECT $names FROM $table"), insert, keptColumns.size)
            }
        }
        execute("DELETE FROM sqlite_sequence WHERE name = '$replacement'")
        execute(
            "INSERT INTO sqlite_sequence (name, seq) " +
                "SELECT '$replacement', seq FROM sqlite_sequence WHERE name = '$table'",
        )
        execute("DROP TABLE $table")
        execute("ALTER TABLE $replacement RENAME TO $table")
    }

    /** Inserts each of [rows] with [insert]: its first [keptCount] columns as they are, then its vector as bytes. */
    private fun copyRows(rows: ResultSet, insert: PreparedStatement, keptCount: Int) = rows.use {
        while (rows.next()) {
            for (column in 1..keptCount) insert.setObject(column, rows.getObject(column))
            insert.setBytes(keptCount + 1, float32Bytes(rows.getString(keptCount + 1)))
            insert.executeUpdate()
        }
    }

    /** The little-endian float32 bytes of the JSON number array [json]. */
    private fun float32Bytes(json: String): ByteArray {
        val coordinates = json.trim().removeSurrounding("[", "]").split(',').map { it.trim().toFloat() }
        val bytes = ByteBuffer.allocate(coordinates.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        coordinates.forEach(bytes::putFloat)
        return bytes.array()
    }

    private fun Connection.execute(sql: String) = createStatement().use { it.execute(sql) }
}
