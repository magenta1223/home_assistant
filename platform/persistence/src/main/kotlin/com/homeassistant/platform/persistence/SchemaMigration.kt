package com.homeassistant.platform.persistence

import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationVersion
import org.slf4j.LoggerFactory
import java.io.File
import java.sql.DriverManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Owns the database schema: the versioned SQL migrations under `db/migration` and the Kotlin migrations registered
 * here build it and change it, and a database about to be changed is copied to the `backups` folder beside it first.
 */
internal object SchemaMigration {
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * Applies the migrations the database at [dbPath] has not run yet, after backing it up when it already holds
     * tables. A database the application created before migrations existed has the version 1 schema and is recorded
     * as version 1 without running it.
     *
     * Each migration runs in its own transaction, so a failing one is rolled back and throws, and the earlier ones
     * stay applied; a failing backup throws before any migration runs.
     */
    fun migrate(dbPath: String) {
        val flyway = Flyway.configure()
            .dataSource("jdbc:sqlite:$dbPath", null, null)
            .baselineOnMigrate(true)
            .baselineVersion(BASELINE_VERSION)
            .javaMigrations(StoreEmbeddingVectorsAsFloat32Blobs())
            .load()
        if (holdsTables(dbPath)) {
            flyway.info().pending().firstOrNull { it.version > BASELINE_VERSION }?.let { backUp(dbPath, it.version) }
        }
        flyway.migrate()
    }

    private fun holdsTables(dbPath: String): Boolean =
        DriverManager.getConnection("jdbc:sqlite:$dbPath").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT EXISTS (SELECT 1 FROM sqlite_master WHERE type = 'table')").use { it.getBoolean(1) }
            }
        }

    private fun backUp(dbPath: String, next: MigrationVersion) {
        val database = File(dbPath).absoluteFile
        val backup = database.resolveSibling("backups").resolve(
            "${database.nameWithoutExtension}-pre-V$next-${LocalDateTime.now().format(BACKUP_TIME)}.sqlite",
        )
        backup.parentFile.mkdirs()
        DriverManager.getConnection("jdbc:sqlite:$dbPath").use { connection ->
            connection.prepareStatement("VACUUM INTO ?").use {
                it.setString(1, backup.path)
                it.execute()
            }
        }
        log.info("Backed up {} to {} before migrating it to V{}", database, backup, next)
    }

    private val BASELINE_VERSION = MigrationVersion.fromVersion("1")
    private val BACKUP_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
}
