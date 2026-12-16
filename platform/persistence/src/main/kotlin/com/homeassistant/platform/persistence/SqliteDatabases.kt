package com.homeassistant.platform.persistence

import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

/**
 * One SQLite file opened twice: [reader] for transactions that only read and [writer] for every transaction that
 * writes. In WAL mode a reader never queues behind the writer, while writers stay serialized because each one begins
 * with `BEGIN IMMEDIATE`. A transaction that writes keeps its own reads on [writer].
 */
class SqliteDatabases(private val reader: Database, private val writer: Database) {
    /** Runs [statement] in a read-only transaction that sees the last committed state without waiting for a writer. */
    fun <T> read(statement: JdbcTransaction.() -> T): T = transaction(reader, statement = statement)

    /** Runs [statement] in a transaction that holds the write lock from its first statement until it commits. */
    fun <T> write(statement: JdbcTransaction.() -> T): T = transaction(writer, statement = statement)
}
