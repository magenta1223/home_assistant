package com.homeassistant.platform.persistence

import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SqliteDatabasesTest {
    @Test fun `a read does not wait for a writer that holds the write lock`() = withDatabase { db ->
        db.write {
            exec("CREATE TABLE probe(key TEXT NOT NULL)")
            exec("INSERT INTO probe VALUES ('committed')")
        }
        val writing = CountDownLatch(1)
        val release = CountDownLatch(1)
        val writer = CompletableFuture.runAsync {
            db.write {
                exec("INSERT INTO probe VALUES ('uncommitted')")
                writing.countDown()
                release.await()
            }
        }
        try {
            assertTrue(writing.await(10, TimeUnit.SECONDS))
            val elapsed = measureTimeMillis {
                assertEquals(listOf("committed"), db.read { exec("SELECT key FROM probe") { rows -> generateSequence { rows.takeIf { it.next() }?.getString(1) }.toList() } })
            }
            assertTrue(elapsed < READ_WITHOUT_WAITING_MILLIS, "read waited $elapsed ms for the writer")
        } finally {
            release.countDown()
            writer.get(10, TimeUnit.SECONDS)
        }
    }

    @Test fun `the read side refuses to write`() = withDatabase { db ->
        assertFails { db.read { exec("CREATE TABLE probe(x INTEGER)") } }
    }

    @Test fun `a unit of work reads what it has written before it commits`() = withDatabase { db ->
        db.write { exec("CREATE TABLE probe(key TEXT NOT NULL)") }

        val seen = db.execute {
            db.write { exec("INSERT INTO probe VALUES ('written')") }
            db.read { keysIn() }
        }

        assertEquals(listOf("written"), seen)
    }

    @Test fun `a failed unit of work commits none of its writes`() = withDatabase { db ->
        db.write { exec("CREATE TABLE probe(key TEXT NOT NULL)") }

        assertFails {
            db.execute {
                db.write { exec("INSERT INTO probe VALUES ('first')") }
                db.write { exec("INSERT INTO probe VALUES ('second')") }
                error("the use case failed")
            }
        }

        assertEquals(emptyList(), db.read { keysIn() })
    }

    @Test fun `an action after commit sees what the whole unit of work wrote`() = withDatabase { db ->
        db.write { exec("CREATE TABLE probe(key TEXT NOT NULL)") }
        val seen = mutableListOf<List<String>>()

        db.execute {
            db.write {
                exec("INSERT INTO probe VALUES ('first')")
                db.afterCommit {
                    seen += CompletableFuture.supplyAsync { db.read { keysIn() } }.get(10, TimeUnit.SECONDS)
                }
            }
            db.write { exec("INSERT INTO probe VALUES ('second')") }
        }

        assertEquals(listOf(listOf("first", "second")), seen)
    }

    @Test fun `an action after commit does not run when the unit of work fails`() = withDatabase { db ->
        var ran = false

        assertFails {
            db.execute {
                db.afterCommit { ran = true }
                error("the use case failed")
            }
        }

        assertFalse(ran)
    }

    @Test fun `an action after commit runs at once outside a write`() = withDatabase { db ->
        var ran = false

        db.afterCommit { ran = true }

        assertTrue(ran)
    }

    private fun JdbcTransaction.keysIn(): List<String> =
        exec("SELECT key FROM probe") { rows -> generateSequence { rows.takeIf { it.next() }?.getString(1) }.toList() }.orEmpty()

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("sqlite-databases", ".db")
        try { block(DatabaseFactory.init(path.toString())) }
        finally { listOf("", "-wal", "-shm").forEach { Files.deleteIfExists(path.resolveSibling(path.fileName.toString() + it)) } }
    }

    private companion object {
        /** Far below the 5 s busy timeout a waiting read would take. */
        const val READ_WITHOUT_WAITING_MILLIS = 1_000L
    }
}
