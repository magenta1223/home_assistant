package com.homeassistant.platform.persistence

import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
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
