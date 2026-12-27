package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.port.outbound.RecentImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.*

class SourceImportJobQueueRepositoryTest {
    private val owner = UserId("owner")
    private val source = SourceDescriptor("test", "chat")
    private val access = AccessControl.restricted(listOf(owner, UserId("member")))

    @Test fun `an enqueued job keeps its records, reference and audience`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        val submission = submissionWithReference(db)
        val enqueued = jobs.enqueue(submission, now = 0)
        assertEquals(submission, enqueued.submission)
        assertEquals(SourceImportJobStatus.PENDING, enqueued.status)
        assertEquals(0, enqueued.attempt)
        assertNull(enqueued.recordCount)
        assertNull(enqueued.lastError)
    }

    @Test fun `a requester sees only their latest jobs, newest first`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        jobs.enqueue(submission(db, "a"), now = 0)
        val second = jobs.enqueue(submission(db, "b"), now = 1)
        val third = jobs.enqueue(submission(db, "c"), now = 2)
        jobs.enqueue(submission(db, "d").copy(requestedBy = UserId("other")), now = 3)

        assertEquals(
            listOf(
                pending(third.id, updatedAt = 2),
                pending(second.id, updatedAt = 1),
            ),
            jobs.findRecentRequestedBy(owner, limit = 2),
        )
    }

    @Test fun `jobs are claimed one at a time, oldest first`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        val first = jobs.enqueue(submission(db, "a"), now = 0)
        val second = jobs.enqueue(submission(db, "b"), now = 0)
        val claimed = assertNotNull(jobs.claimNext(now = 0, window = ClaimWindow(0, -1, 5)))
        assertEquals(first.id, claimed.id)
        assertEquals(SourceImportJobStatus.PROCESSING, claimed.status)
        assertEquals(1, claimed.attempt)
        assertEquals(second.id, jobs.claimNext(now = 0, window = ClaimWindow(0, -1, 5))?.id)
        assertNull(jobs.claimNext(now = 0, window = ClaimWindow(0, -1, 5)))
    }

    @Test fun `a failed job waits for the retry delay and stops after the attempt limit`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        jobs.enqueue(submission(db, "a"), now = 0)
        repeat(2) { attempt ->
            val claimed = assertNotNull(jobs.claimNext(now = 1_000L * attempt, window = ClaimWindow(1_000L * attempt, 0, 2)))
            assertTrue(jobs.markFailed(claimed.id, claimed.attempt, "analysis failed", now = 1_000L * attempt))
            assertNull(jobs.claimNext(now = 1_000L * attempt, window = ClaimWindow(1_000L * attempt - 1, 0, 2)))
        }
        assertNull(jobs.claimNext(now = 10_000L, window = ClaimWindow(10_000L, 0, 2)))
        val failed = jobs.findRecentRequestedBy(owner, limit = 1).single()
        assertEquals(SourceImportJobStatus.FAILED, failed.status)
        assertEquals("analysis failed", failed.lastError)
        assertEquals(2, jobs.findRecentFailedRequestedBy(setOf(owner), limit = 1).single().attempts)
    }

    @Test fun `a stale claim is reclaimed and can no longer complete`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        jobs.enqueue(submission(db, "a"), now = 0)
        val stale = assertNotNull(jobs.claimNext(now = 0, window = ClaimWindow(0, -1, 5)))
        assertNull(jobs.claimNext(now = 500, window = ClaimWindow(0, -1, 5)))
        val fresh = assertNotNull(jobs.claimNext(now = 1_000, window = ClaimWindow(0, 0, 5)))
        assertEquals(stale.id, fresh.id)
        assertEquals(2, fresh.attempt)
        assertFalse(jobs.markCompleted(stale.id, stale.attempt, recordCount = 1, now = 1_000))
        assertTrue(jobs.markCompleted(fresh.id, fresh.attempt, recordCount = 1, now = 1_000))
    }

    @Test fun `a completed job reports its episode count and clears the last error`() = withDatabase { db ->
        val jobs = SourceImportJobQueueRepository(db)
        jobs.enqueue(submission(db, "a"), now = 0)
        val failed = assertNotNull(jobs.claimNext(now = 0, window = ClaimWindow(0, -1, 5)))
        jobs.markFailed(failed.id, failed.attempt, "analysis failed", now = 0)
        val retried = assertNotNull(jobs.claimNext(now = 1_000, window = ClaimWindow(1_000, -1, 5)))
        assertTrue(jobs.markCompleted(retried.id, retried.attempt, recordCount = 3, now = 1_000))
        val completed = jobs.findRecentRequestedBy(owner, limit = 1).single()
        assertEquals(SourceImportJobStatus.COMPLETED, completed.status)
        assertEquals(3, completed.recordCount)
        assertNull(completed.lastError)
        assertNull(jobs.claimNext(now = 10_000, window = ClaimWindow(10_000, 10_000, 5)))
    }

    /** The job [id] of [source] as it is listed before its first attempt. */
    private fun pending(id: Int, updatedAt: Long) =
        RecentImportJob(id, source.name, SourceImportJobStatus.PENDING, recordCount = null, lastError = null, updatedAt)

    private fun submission(db: SqliteDatabases, vararg contents: String): SourceImportSubmission =
        SourceImportSubmission(owner, TEST_HOUSEHOLD, source, saveRecords(db, contents.map { SourceRecordDraft(it, it) }).map { it.id }, referenceId = null, access)

    private fun submissionWithReference(db: SqliteDatabases): SourceImportSubmission {
        val reference = SourceReferenceDraft("guide.pdf", "application/pdf", "pdf".toByteArray())
        val records = saveRecords(db, listOf(SourceRecordDraft("a", "a"), SourceRecordDraft("b", "b", reference)))
        return SourceImportSubmission(owner, TEST_HOUSEHOLD, source, records.map { it.id }, records.last().reference?.id, access)
    }

    private fun saveRecords(db: SqliteDatabases, drafts: List<SourceRecordDraft>) =
        assertIs<SourceRecordSaveResult.Saved>(
            SourceRecordRepositoryImpl(db).save(source, drafts, SUBMITTER, TEST_HOUSEHOLD, access),
        ).newRecords

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("source-import-jobs", ".db")
        try { block(DatabaseFactory.init(path.toString())) }
        finally { Files.deleteIfExists(path) }
    }
}

private val SUBMITTER = UserId("submitter")
