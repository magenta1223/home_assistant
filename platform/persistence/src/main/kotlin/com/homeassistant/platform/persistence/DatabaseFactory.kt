package com.homeassistant.platform.persistence

import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.jetbrains.exposed.v1.jdbc.Database
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteConfig.JournalMode
import org.sqlite.SQLiteConfig.SynchronousMode
import org.sqlite.SQLiteConfig.TransactionMode

/** Opens the application database, migrated to the latest schema, for the persistence adapters of every module. */
object DatabaseFactory {
    /**
     * Brings the SQLite database at [dbPath] to the latest schema with [SchemaMigration], opens it for concurrent HTTP
     * requests and workers, and returns its read and write connections.
     *
     * - WAL journal: readers keep reading while one writer commits, and the writer does not wait for readers.
     * - Synchronous NORMAL: the setting WAL is designed for; a commit survives an application crash and only the
     *   last commits can be lost on power failure.
     * - IMMEDIATE write transactions: every write transaction takes the write lock when it begins, so a transaction
     *   that reads and then writes never has to upgrade its lock, which fails at once in a deadlock no busy timeout
     *   can wait out.
     * - Read-only, deferred read transactions: they take no write lock, so they never queue behind a writer.
     * - Busy timeout: a transaction waits up to [BUSY_TIMEOUT_MILLIS] for the current writer instead of failing.
     */
    fun init(dbPath: String): SqliteDatabases {
        SchemaMigration.migrate(dbPath)
        val url = "jdbc:sqlite:$dbPath"
        val writerConfig = writerConfig()
        val writer = Database.connect(getNewConnection = { writerConfig.createConnection(url) })
        val readerConfig = readerConfig()
        val reader = Database.connect(
            getNewConnection = { readerConfig.createConnection(url) },
            databaseConfig = DatabaseConfig { defaultReadOnly = true },
        )
        return SqliteDatabases(reader, writer)
    }

    private fun writerConfig() = SQLiteConfig().apply {
        setJournalMode(JournalMode.WAL)
        setSynchronous(SynchronousMode.NORMAL)
        transactionMode = TransactionMode.IMMEDIATE
        setBusyTimeout(BUSY_TIMEOUT_MILLIS)
    }

    private fun readerConfig() = SQLiteConfig().apply {
        setReadOnly(true)
        transactionMode = TransactionMode.DEFERRED
        setBusyTimeout(BUSY_TIMEOUT_MILLIS)
    }

    private const val BUSY_TIMEOUT_MILLIS = 5_000
}
