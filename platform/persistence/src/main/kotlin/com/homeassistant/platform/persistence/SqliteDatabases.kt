package com.homeassistant.platform.persistence

import com.homeassistant.sharedkernel.UnitOfWork
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.core.statements.StatementInterceptor
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

/**
 * One SQLite file opened twice: [reader] for transactions that only read and [writer] for every transaction that
 * writes. In WAL mode a reader never queues behind the writer, while writers stay serialized because each one begins
 * with `BEGIN IMMEDIATE`. A transaction that writes keeps its own reads on [writer], and every read and write made
 * inside [execute] joins its one write transaction.
 */
class SqliteDatabases(private val reader: Database, private val writer: Database) : UnitOfWork {
    /**
     * Runs [statement] in a read-only transaction that sees the last committed state without waiting for a writer, or
     * inside the write transaction in progress, so a unit of work reads what it has written.
     */
    fun <T> read(statement: JdbcTransaction.() -> T): T {
        val inProgress = writeInProgress()
        return if (inProgress != null) inProgress.statement() else transaction(reader, statement = statement)
    }

    /** Runs [statement] in a transaction that holds the write lock from its first statement until it commits. */
    fun <T> write(statement: JdbcTransaction.() -> T): T = transaction(writer, statement = statement)

    /** Runs [work] in one write transaction that every [read] and [write] inside it joins. */
    override fun <T> execute(work: () -> T): T = write { work() }

    /**
     * Runs [action] once the write transaction in progress has committed, and never when it rolls back; at once when
     * none is in progress.
     */
    fun afterCommit(action: () -> Unit) {
        val inProgress = writeInProgress() ?: return action()
        inProgress.registerInterceptor(object : StatementInterceptor {
            override fun afterCommit(transaction: Transaction) = action()
        })
    }

    private fun writeInProgress(): JdbcTransaction? = TransactionManager.currentOrNull()?.takeIf { it.db == writer }
}
