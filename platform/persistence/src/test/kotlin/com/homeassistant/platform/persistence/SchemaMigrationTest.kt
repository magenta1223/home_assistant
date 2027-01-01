package com.homeassistant.platform.persistence

import org.flywaydb.core.Flyway
import org.flywaydb.core.api.FlywayException
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SchemaMigrationTest {
    @Test fun `an empty database is migrated to the latest version without a backup`() = withDirectory { dir ->
        DatabaseFactory.init(dir.resolve("home.sqlite").path)

        assertEquals(
            (1..22).map(Int::toString),
            query(dir.resolve("home.sqlite"), "SELECT version FROM flyway_schema_history ORDER BY installed_rank"),
        )
        assertFalse(dir.resolve("backups").exists())
    }

    @Test fun `a database from before migrations is backed up, then moved into households with its rows kept`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        createLegacyDatabase(file)

        DatabaseFactory.init(file.path)

        assertEquals(listOf("alice:h1:ADMIN", "bob:h1:MEMBER", "carol:h1:MEMBER"),
            query(file, "SELECT user_id || ':' || household_id || ':' || role FROM household_members ORDER BY user_id"))
        assertEquals(listOf("1:h1:HOUSEHOLD", "2:h1:RESTRICTED"),
            query(file, "SELECT id || ':' || household_id || ':' || visibility FROM source_records ORDER BY id"))
        assertEquals(listOf("7:h1:HOUSEHOLD:a day out"),
            query(file, "SELECT id || ':' || household_id || ':' || visibility || ':' || title FROM episodes"))
        assertEquals(listOf("1:PENDING:chat:talk:bob:300", "2:PENDING:chat:note:carol:300"),
            query(file, "SELECT source_record_id || ':' || status || ':' || source_type || ':' || source_name || ':' || submitted_by || ':' || recorded_at FROM xmemory_source_record_extractions ORDER BY source_record_id"))
        assertEquals(listOf("3:h1:HOUSEHOLD"), query(file, "SELECT id || ':' || household_id || ':' || visibility FROM source_import_jobs"))
        assertEquals(listOf("4:h1"), query(file, "SELECT id || ':' || household_id FROM component_groups"))
        assertEquals(listOf("1:4"), query(file, "SELECT component_id || ':' || group_id FROM component_group_memberships"))
        assertEquals(listOf("episodes:9"), query(file, "SELECT name || ':' || seq FROM sqlite_sequence WHERE name = 'episodes'"))
        assertEquals(emptyList(), query(file, "SELECT invitation_id FROM household_invitations"))
        assertEquals(emptyList(), query(file, "PRAGMA foreign_key_check"))
        val backup = dir.resolve("backups").listFiles()!!.single()
        assertTrue(backup.name.matches(Regex("""home-pre-V2-\d{8}-\d{6}\.sqlite""")), backup.name)
        assertEquals(listOf("PUBLIC"), query(backup, "SELECT visibility FROM episodes"))
    }

    @Test fun `users with no household at all are put in a new one led by the first to register`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        execute(file, schemaVersion1() + listOf(
            "INSERT INTO registered_users VALUES ('later', 'Later', 20, 20)",
            "INSERT INTO registered_users VALUES ('first', 'First', 10, 10)",
        ))

        DatabaseFactory.init(file.path)

        assertEquals(listOf("first:ADMIN", "later:MEMBER"), query(file, "SELECT user_id || ':' || role FROM household_members ORDER BY user_id"))
        assertEquals(1, query(file, "SELECT DISTINCT household_id FROM household_members").size)
        assertEquals(query(file, "SELECT household_id FROM households"), query(file, "SELECT DISTINCT household_id FROM household_members"))
    }

    @Test fun `a database already on the latest schema starts without migrating or backing up`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        createLegacyDatabase(file)
        DatabaseFactory.init(file.path)
        val history = query(file, "SELECT installed_rank || ':' || version FROM flyway_schema_history")

        DatabaseFactory.init(file.path)

        assertEquals(history, query(file, "SELECT installed_rank || ':' || version FROM flyway_schema_history"))
        assertEquals(1, dir.resolve("backups").listFiles()!!.size)
    }

    @Test fun `V16 stores every vector as float32 bytes and keeps the rows, schema, indexes, sequence and foreign keys`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        migrateTo(file, version = "15")
        execute(file, vectorsOfVersion15(episodeVector = "[1.0]"))
        val schema = schemaButLaterChanges(file)

        DatabaseFactory.init(file.path)

        assertEquals(listOf("c1:1:9A99193FCDCC4C3F", "c2:1:9A99193FCDCC4C3F"), query(file,
            "SELECT cache_key || ':' || component_id || ':' || hex(vector) " +
                "FROM component_embeddings ORDER BY cache_key"))
        assertEquals(listOf("e1:7:h:0000803F"), query(file,
            "SELECT cache_key || ':' || episode_id || ':' || content_hash || ':' || hex(vector) " +
                "FROM episode_embeddings"))
        assertEquals(listOf("4:h1:2:9A99193FCDCC4C3F", "5:h1:1:9A99193FCDCC4C3F"), query(file,
            "SELECT id || ':' || household_id || ':' || revision || ':' || hex(centroid) " +
                "FROM component_groups ORDER BY id"))
        // RENAME TO stores the table name quoted; component_groups was already renamed by V5.
        assertEquals(schema.map {
            it.replace("vector TEXT NOT NULL", "vector BLOB NOT NULL")
                .replace("centroid TEXT NOT NULL", "centroid BLOB NOT NULL")
                .replace("CREATE TABLE component_embeddings ", "CREATE TABLE \"component_embeddings\" ")
                .replace("CREATE TABLE episode_embeddings ", "CREATE TABLE \"episode_embeddings\" ")
        }, schemaButLaterChanges(file))
        assertEquals(listOf("component_groups:9"),
            query(file, "SELECT name || ':' || seq FROM sqlite_sequence WHERE name LIKE 'component_groups%'"))
        assertEquals(emptyList(), query(file, "PRAGMA foreign_key_check"))
        assertTrue(dir.resolve("backups").listFiles()!!.single().name.startsWith("home-pre-V16-"))
    }

    @Test fun `a vector V16 cannot convert leaves the database on version 15 with its vectors`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        migrateTo(file, version = "15")
        execute(file, vectorsOfVersion15(episodeVector = "[0.6, \"x\"]"))
        val schema = query(file, SCHEMA)

        assertFailsWith<FlywayException> { DatabaseFactory.init(file.path) }

        assertEquals("15", query(file, "SELECT max(CAST(version AS INTEGER)) FROM flyway_schema_history").single())
        assertEquals(schema, query(file, SCHEMA))
        assertEquals(listOf("[0.6,0.8]", "[0.6000000000000001, 0.7999999999999999]"),
            query(file, "SELECT vector FROM component_embeddings ORDER BY cache_key"))
        assertTrue(dir.resolve("backups").listFiles()!!.single().name.startsWith("home-pre-V16-"))
    }

    @Test fun `V22 keeps a waiting notification unread, takes earlier ones as read and drops delivered deliveries`() = withDirectory { dir ->
        val file = dir.resolve("home.sqlite")
        migrateTo(file, version = "21")
        execute(file, listOf(
            "INSERT INTO notification_outbox VALUES " +
                "(1, 'al', 'sent', 'b', '/todo?id=1', 100, 100, 0, NULL, 150, NULL), " +
                "(2, 'al', 'failed', 'b', '/todo?id=2', 200, 200, 5, 'x', NULL, 250), " +
                "(3, 'bo', 'waiting', 'b', '/todo?id=3', 300, 360, 1, 'x', NULL, NULL)",
        ))

        DatabaseFactory.init(file.path)

        assertEquals(
            listOf("1:al:sent:b:/todo?id=1:100", "2:al:failed:b:/todo?id=2:200", "3:bo:waiting:b:/todo?id=3:300"),
            query(file, "SELECT id || ':' || recipient_id || ':' || title || ':' || " +
                "body || ':' || path || ':' || created_at " +
                "FROM notifications ORDER BY id"),
        )
        assertEquals(
            listOf("1:100:100", "2:200:200"),
            query(file, "SELECT id || ':' || seen_at || ':' || read_at " +
                "FROM notifications WHERE read_at IS NOT NULL ORDER BY id"),
        )
        assertEquals(
            listOf("2:200:5:x:250", "3:360:1:x:"),
            query(file, "SELECT notification_id || ':' || next_attempt_at || ':' || " +
                "failed_attempts || ':' || last_error || ':' || COALESCE(abandoned_at, '') " +
                "FROM notification_outbox ORDER BY notification_id"),
        )
    }

    /**
     * 뒤 버전이 바꾸는 부분을 뺀 schema. V17·V18·V19가 바꾸는 todos 테이블, V20·V21이 추가하는 지식 제안과 일정
     * 테이블, V22가 바꾸는 알림 테이블을 뺀다.
     */
    private fun schemaButLaterChanges(file: File): List<String> =
        query(file, SCHEMA).filterNot {
            it.startsWith("table:todos:") || " ON todos " in it || "knowledge_proposals" in it ||
                "calendar_event" in it || "notification" in it
        }

    private fun migrateTo(file: File, version: String) {
        Flyway.configure()
            .dataSource("jdbc:sqlite:${file.path}", null, null)
            .javaMigrations(StoreEmbeddingVectorsAsFloat32Blobs())
            .target(version)
            .load()
            .migrate()
    }

    /**
     * Household h1 with one Episode, its two Components and their vectors, one written with double coordinates, in
     * two Groups whose id sequence is ahead of their ids; the Episode's vector is [episodeVector].
     */
    private fun vectorsOfVersion15(episodeVector: String) = listOf(
        "INSERT INTO households VALUES ('h1', 100)",
        "INSERT INTO episodes VALUES (7, 'alice', 'h1', 'a day out', 'content', 'HOUSEHOLD', 'e7', 400)",
        "INSERT INTO components VALUES (1, 'went out', 7), (2, 'came back', 7)",
        "INSERT INTO component_embeddings VALUES ('c1', 1, 'v', 'm', 'f', '[0.6,0.8]')",
        "INSERT INTO component_embeddings VALUES ('c2', 1, 'v', 'm', 'f', '[0.6000000000000001, 0.7999999999999999]')",
        "INSERT INTO episode_embeddings VALUES ('e1', 7, 'h', 'm', 'f', '$episodeVector')",
        "INSERT INTO component_groups VALUES (4, 'h1', 2, '[0.6,0.8]'), (5, 'h1', 1, '[0.6,0.8]')",
        "UPDATE sqlite_sequence SET seq = 9 WHERE name = 'component_groups'",
        "INSERT INTO component_group_memberships VALUES (1, 4, 'c1'), (2, 5, 'c2')",
    )

    /**
     * Household h1 with alice and bob joined at the same time (alice registered first), carol in no household, and
     * shared rows written before households stamped them.
     */
    private fun createLegacyDatabase(file: File) = execute(file, schemaVersion1() + listOf(
        "INSERT INTO registered_users VALUES ('bob', 'Bob', 2, 2), ('alice', 'Alice', 1, 1), ('carol', 'Carol', 3, 3)",
        "INSERT INTO households VALUES ('h1', 100)",
        "INSERT INTO household_members VALUES ('h1', 'bob', 200), ('h1', 'alice', 200)",
        "INSERT INTO source_records VALUES (1, 'chat', 'talk', 'content', 'k1', 300, 'bob', 'PUBLIC', NULL)",
        "INSERT INTO source_records VALUES (2, 'chat', 'note', 'content', 'k2', 300, 'carol', 'RESTRICTED', NULL)",
        "INSERT INTO source_record_viewers VALUES (2, 'carol')",
        "INSERT INTO source_import_jobs VALUES (3, 'carol', 'chat', 'talk', NULL, 'PUBLIC', 'DONE', 1, 1, NULL, 300)",
        "INSERT INTO episodes VALUES (7, 'alice', 'a day out', 'content', 'PUBLIC', 'e7', 400)",
        "UPDATE sqlite_sequence SET seq = 9 WHERE name = 'episodes'",
        "INSERT INTO episode_evidence VALUES (7, 1)",
        "INSERT INTO components VALUES (1, 'went out', 7)",
        "INSERT INTO component_embeddings VALUES ('c1', 1, 'v', 'm', 'f', '[1.0]')",
        "INSERT INTO component_groups VALUES (4, 1, '[1.0]')",
        "INSERT INTO component_group_memberships VALUES (1, 4, 'c1')",
        "INSERT INTO household_invitations VALUES ('code', 'h1', 500)",
    ))

    private fun schemaVersion1(): List<String> =
        javaClass.getResource("/db/migration/V1__baseline.sql")!!.readText().split(";").filter { it.lines().any { line -> line.isNotBlank() && !line.startsWith("--") } }

    private fun execute(file: File, statements: List<String>) = connect(file).use { connection ->
        connection.createStatement().use { statement -> statements.forEach(statement::execute) }
    }

    private fun query(file: File, sql: String): List<String> = connect(file).use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { rows -> generateSequence { if (rows.next()) rows.getString(1) else null }.toList() }
        }
    }

    private fun connect(file: File): Connection = DriverManager.getConnection("jdbc:sqlite:${file.path}")

    private fun withDirectory(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("schema-migration").toFile()
        try { block(dir) } finally { dir.deleteRecursively() }
    }

    private companion object {
        const val SCHEMA = "SELECT type || ':' || name || ':' || sql FROM sqlite_master " +
            "WHERE name NOT LIKE 'sqlite_autoindex%' AND name <> 'flyway_schema_history' ORDER BY name"
    }
}
