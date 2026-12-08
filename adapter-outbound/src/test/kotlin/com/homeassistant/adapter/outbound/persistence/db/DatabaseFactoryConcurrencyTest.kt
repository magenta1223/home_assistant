package com.homeassistant.adapter.outbound.persistence.db

import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.repo.source.SourceRecordRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.sourceimport.SourceImportJobQueueRepository
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DatabaseFactoryConcurrencyTest {
    private val source = SourceDescriptor("test", "concurrent")

    @Test fun `concurrent writers that read before they write all succeed`() = withDatabase { db ->
        val records = SourceRecordRepositoryImpl(db)

        val saved = concurrently { thread ->
            (0 until SAVES_PER_THREAD).map { save ->
                records.save(source, listOf(SourceRecordDraft("record-$thread-$save", "content")), SUBMITTER, TEST_HOUSEHOLD)
            }
        }.flatten()

        assertEquals(THREADS * SAVES_PER_THREAD, saved.sumOf { assertIs<SourceRecordSaveResult.Saved>(it).newRecords.size })
        val all = (0 until THREADS).flatMap { thread -> (0 until SAVES_PER_THREAD).map { SourceRecordDraft("record-$thread-$it", "content") } }
        assertEquals(THREADS * SAVES_PER_THREAD, assertIs<SourceRecordSaveResult.Saved>(records.save(source, all, SUBMITTER, TEST_HOUSEHOLD)).alreadyStoredRecords.size)
    }

    @Test fun `concurrent claims take every queued job exactly once`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        val queued = (1..THREADS * SAVES_PER_THREAD).map {
            jobs.enqueue(SourceImportSubmission(UserId("owner"), TEST_HOUSEHOLD, source, emptyList(), referenceId = null, AccessControl.HOUSEHOLD), now = 0).id
        }

        val claimed = concurrently {
            generateSequence { jobs.claimNext(now = 0, retryBefore = 0, staleProcessingBefore = -1, maxAttempts = 5) }
                .map { it.id }
                .toList()
        }.flatten()

        assertEquals(queued.sorted(), claimed.sorted())
    }

    /** Runs [work] on [THREADS] threads released at the same moment and returns each thread's result. */
    private fun <T> concurrently(work: (thread: Int) -> T): List<T> {
        val executor = Executors.newFixedThreadPool(THREADS)
        try {
            val start = CountDownLatch(1)
            val results = (0 until THREADS).map { thread -> executor.submit<T> { start.await(); work(thread) } }
            start.countDown()
            return results.map { it.get(1, TimeUnit.MINUTES) }
        } finally {
            executor.shutdown()
            executor.awaitTermination(1, TimeUnit.MINUTES)
        }
    }

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("concurrent-writes", ".db")
        try { block(DatabaseFactory.init(path.toString())) }
        finally { listOf("", "-wal", "-shm").forEach { Files.deleteIfExists(path.resolveSibling(path.fileName.toString() + it)) } }
    }

    private companion object {
        const val THREADS = 8
        const val SAVES_PER_THREAD = 25
    }
}

private val SUBMITTER = UserId("submitter")
