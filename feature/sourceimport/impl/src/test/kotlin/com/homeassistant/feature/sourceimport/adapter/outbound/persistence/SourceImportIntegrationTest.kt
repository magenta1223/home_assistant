package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceDocumentDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.api.port.inbound.InvalidAllowedUsersException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAccessConflictException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.port.inbound.SourceAnalysisResult
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpretation
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpretationResult
import com.homeassistant.feature.sourceimport.port.outbound.SourceReferenceInterpreter
import com.homeassistant.feature.sourceimport.usecase.AnalyzeSubmittedSourcesService
import com.homeassistant.feature.sourceimport.usecase.HouseholdImportBacklogService
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.RetryPolicy
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceImportIntegrationTest {
    @Test
    fun `audience conflict reports the existing access scope`() = withDatabase { db ->
        val request = request("same", AccessControl.restricted(listOf(USER_ID)))
        assertIs<SourceRecordSaveResult.Saved>(SourceRecordRepositoryImpl(db).save(request.source.source, request.source.records, USER_ID, TEST_HOUSEHOLD, AccessControl.HOUSEHOLD))

        val failure = assertFailsWith<SourceAccessConflictException> { submission(db).submit(request) }

        assertEquals(AccessControl.HOUSEHOLD, failure.existingAccess)
    }

    @Test
    fun `unknown audience user is rejected before source data is stored`() = withDatabase { db ->
        val request = request("restricted", AccessControl.restricted(listOf(UserId("unknown-member"))))

        assertFailsWith<InvalidAllowedUsersException> { submission(db).submit(request) }

        assertEquals(1, resubmit(db, request).newRecords.size)
    }

    @Test
    fun `a household member may read the submission, someone outside the household may not`() = withDatabase { db ->
        submission(db).submit(request("member", AccessControl.restricted(listOf(USER_ID, OTHER_USER_ID))))
        val rejected = assertFailsWith<InvalidAllowedUsersException> {
            submission(db).submit(request("outsider", AccessControl.restricted(listOf(OUTSIDER.userId))))
        }

        assertEquals(setOf(OUTSIDER.userId.value), rejected.userIds)
    }

    @Test
    fun `an admin sees how the household's imports are going, without other households' jobs`() = withDatabase { db ->
        val reference = SourceReferenceDraft("broken.pdf", "application/pdf", "broken".toByteArray())
        submission(db).submit(referenceRequest(reference))
        worker(db, SourceReferenceInterpreter { SourceReferenceInterpretationResult.Rejected("PDF reference could not be opened") }).analyzeReadyJobs()
        submission(db).submit(request("waiting"))
        SourceImportJobQueueRepository(db).enqueue(
            SourceImportSubmission(OUTSIDER.userId, HouseholdId("household-2"), SourceDescriptor("test", "outside"), emptyList(), null, AccessControl.HOUSEHOLD),
            now = 0,
        )

        val backlog = backlog(db).backlogOf(USER_ID)

        assertEquals(mapOf(SourceImportJobStatus.PENDING to 1, SourceImportJobStatus.FAILED to 1), backlog.jobCounts)
        assertEquals(listOf("PDF reference could not be opened"), backlog.recentFailures.map { it.lastError })
        assertEquals(1, backlog.recentFailures.single().attempts)
    }

    @Test
    fun `only an admin sees the import backlog`() = withDatabase { db ->
        assertFailsWith<PermissionDeniedException> { backlog(db).backlogOf(OTHER_USER_ID) }
    }

    @Test
    fun `a completed job announces the submitter's stored records`() = withDatabase { db ->
        val submitted = submission(db).submit(request("a"))
        val published = mutableListOf<SourceRecordsStored>()

        val analyzed = worker(db, listener = { published += it }).analyzeReadyJobs()

        assertEquals(listOf(SourceAnalysisResult.Completed(submitted.jobId, 1)), analyzed)
        val records = SourceRecordRepositoryImpl(db).findByIds(published.single().recordIds)
        assertEquals(listOf(USER_ID), records.map { it.submittedBy })
        assertEquals(listOf("content-a"), records.map { it.content })
    }

    @Test
    fun `renamed cumulative import stores and counts only the new records`() = withDatabase { db ->
        val original = SourceDescriptor("kakao", "original.txt")
        assertIs<SourceRecordSaveResult.Saved>(SourceRecordRepositoryImpl(db).save(original, listOf(draft("old-1"), draft("old-2")), USER_ID, TEST_HOUSEHOLD))

        val submitted = submission(db).submit(
            SourceImportRequest(USER_ID, SourceDocumentDraft(original.copy(name = "renamed.txt"), listOf(draft("old-1"), draft("old-2"), draft("new")))),
        )

        assertEquals(1, submitted.importedRecordCount)
        assertEquals(2, submitted.alreadyStoredRecordCount)
        assertEquals(Visibility.HOUSEHOLD, submitted.visibility)
        assertEquals(listOf(SourceAnalysisResult.Completed(submitted.jobId, 1)), worker(db).analyzeReadyJobs())
    }

    @Test
    fun `only the submitter can see how the job went`() = withDatabase { db ->
        val submitted = submission(db).submit(request("a"))
        worker(db).analyzeReadyJobs()

        val report = submission(db).findRecentJobs(USER_ID).single()

        assertEquals(submitted.jobId, report.jobId)
        assertEquals("source", report.sourceName)
        assertEquals(SourceImportJobStatus.COMPLETED, report.status)
        assertEquals(1, report.recordCount)
        assertNull(report.lastError)
        assertTrue(submission(db).findRecentJobs(OTHER_USER_ID).isEmpty())
    }

    @Test
    fun `reference interpretations are stored as records of the submitted source`() = withDatabase { db ->
        val reference = SourceReferenceDraft("manual.pdf", "application/pdf", "original".toByteArray())
        val interpreter = SourceReferenceInterpreter {
            SourceReferenceInterpretationResult.Interpreted(
                listOf(
                    SourceReferenceInterpretation("page-1", "첫 페이지 해석"),
                    SourceReferenceInterpretation("page-2", "둘째 페이지 해석"),
                ),
            )
        }
        val submitted = submission(db).submit(referenceRequest(reference))
        val published = mutableListOf<SourceRecordsStored>()

        val analyzed = worker(db, interpreter, listener = { published += it }).analyzeReadyJobs()

        assertEquals(1, submitted.importedRecordCount)
        assertEquals(listOf(SourceAnalysisResult.Completed(submitted.jobId, 3)), analyzed)
        val records = SourceRecordRepositoryImpl(db).findByIds(published.single().recordIds)
        assertEquals(
            listOf("직접 입력한 내용", "[reference: manual.pdf, page-1]", "[reference: manual.pdf, page-2]"),
            records.map { it.content.lines().first() },
        )
        assertTrue(records[1].content.contains("첫 페이지 해석"))
        assertEquals(AccessControl.restricted(listOf(USER_ID)), records[2].access)
    }

    @Test
    fun `a rejected reference fails the job, stores no reference record and announces nothing`() = withDatabase { db ->
        val reference = SourceReferenceDraft("broken.pdf", "application/pdf", "broken".toByteArray())
        val interpreter = SourceReferenceInterpreter { SourceReferenceInterpretationResult.Rejected("PDF reference could not be opened") }
        val submitted = submission(db).submit(referenceRequest(reference))
        val published = mutableListOf<SourceRecordsStored>()

        val analyzed = worker(db, interpreter, listener = { published += it }).analyzeReadyJobs()

        assertEquals(listOf(SourceAnalysisResult.Failed(submitted.jobId, "PDF reference could not be opened")), analyzed)
        assertEquals(listOf("직접 입력한 내용"), storedContents(db))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `a failing listener fails the job so its records are announced again on retry`() = withDatabase { db ->
        val submitted = submission(db).submit(request("a"))
        val published = mutableListOf<SourceRecordsStored>()

        val failed = worker(db, listener = { error("memory unavailable") }).analyzeReadyJobs()
        val retried = worker(db, listener = { published += it }, retryDelayMillis = 0).analyzeReadyJobs()

        assertEquals(listOf(SourceAnalysisResult.Failed(submitted.jobId, "memory unavailable")), failed)
        assertEquals(listOf(SourceAnalysisResult.Completed(submitted.jobId, 1)), retried)
        assertEquals(listOf("content-a"), SourceRecordRepositoryImpl(db).findByIds(published.single().recordIds).map { it.content })
    }

    @Test
    fun `ready jobs are analyzed oldest first until none is ready`() = withDatabase { db ->
        val first = submission(db).submit(request("a"))
        val second = submission(db).submit(request("b"))

        assertEquals(
            listOf(SourceAnalysisResult.Completed(first.jobId, 1), SourceAnalysisResult.Completed(second.jobId, 1)),
            worker(db).analyzeReadyJobs(),
        )
        assertTrue(worker(db).analyzeReadyJobs().isEmpty())
    }

    @Test
    fun `the submitter's open pages are told when a job is queued, starts and completes`() = withDatabase { db ->
        val shown = mutableListOf<SourceImportJobStatus>()
        val showAgain = PublishLiveUpdate { topic, viewers ->
            assertEquals(LiveUpdateTopic("import-jobs") to setOf(USER_ID), topic to viewers)
            shown += submission(db).findRecentJobs(USER_ID).single().status
        }

        submission(db, showAgain).submit(request("a"))
        worker(db, publishLiveUpdate = showAgain).analyzeReadyJobs()

        assertEquals(
            listOf(SourceImportJobStatus.PENDING, SourceImportJobStatus.PROCESSING, SourceImportJobStatus.COMPLETED),
            shown,
        )
    }

    @Test
    fun `the submitter's open pages are told when a job fails`() = withDatabase { db ->
        submission(db).submit(request("a"))
        val shown = mutableListOf<SourceImportJobStatus>()

        worker(
            db,
            listener = { error("memory unavailable") },
            publishLiveUpdate = { _, _ -> shown += submission(db).findRecentJobs(USER_ID).single().status },
        ).analyzeReadyJobs()

        assertEquals(listOf(SourceImportJobStatus.PROCESSING, SourceImportJobStatus.FAILED), shown)
    }

    private fun submission(
        db: SqliteDatabases,
        publishLiveUpdate: PublishLiveUpdate = PublishLiveUpdate { _, _ -> },
    ) = SourceImportService(
        sourceRecords = SourceRecordRepositoryImpl(db),
        jobs = SourceImportJobQueueRepository(db),
        household = HomeMembers,
        publishLiveUpdate = publishLiveUpdate,
    )

    private fun backlog(db: SqliteDatabases) = HouseholdImportBacklogService(
        jobs = SourceImportJobQueueRepository(db),
        household = HomeMembers,
        permissions = { it == USER_ID },
    )

    /** [USER], the admin, and [OTHER_USER] share [HOME]; [OUTSIDER] is in no household. */
    private object HomeMembers : HouseholdMembers {
        override fun findMembersOf(userId: UserId): List<RegisteredUser> =
            if (findHouseholdOf(userId) == HOME) listOf(USER, OTHER_USER) else emptyList()

        override fun findHouseholdOf(userId: UserId): HouseholdId? = HOME.takeIf { userId == USER_ID || userId == OTHER_USER_ID }
    }

    private fun worker(
        db: SqliteDatabases,
        interpreter: SourceReferenceInterpreter = SourceReferenceInterpreter { error("no reference expected") },
        listener: SourceRecordsStoredListener = SourceRecordsStoredListener {},
        retryDelayMillis: Long = 60_000L,
        publishLiveUpdate: PublishLiveUpdate = PublishLiveUpdate { _, _ -> },
    ) = AnalyzeSubmittedSourcesService(
        jobs = SourceImportJobQueueRepository(db),
        sourceRecords = SourceRecordRepositoryImpl(db),
        referenceInterpreter = interpreter,
        listeners = listOf(listener),
        publishLiveUpdate = publishLiveUpdate,
        retryPolicy = RetryPolicy.DEFAULT.copy(retryDelayMillis = retryDelayMillis),
    )

    /** The content of every record stored in [db], in the order they were stored. */
    private fun storedContents(db: SqliteDatabases): List<String> =
        db.read { SourceRecordTable.selectAll().orderBy(SourceRecordTable.id).map { it[SourceRecordTable.content] } }

    private fun request(key: String, access: AccessControl = AccessControl.HOUSEHOLD) = SourceImportRequest(
        userId = USER_ID,
        source = SourceDocumentDraft(SourceDescriptor("test", "source"), listOf(draft(key))),
        access = access,
    )

    private fun referenceRequest(reference: SourceReferenceDraft) = SourceImportRequest(
        userId = USER_ID,
        source = SourceDocumentDraft(
            SourceDescriptor("text", "manual"),
            listOf(SourceRecordDraft("typed", "직접 입력한 내용", recordedAt = 0)),
            reference,
        ),
        access = AccessControl.restricted(listOf(USER_ID)),
    )

    private fun draft(key: String) = SourceRecordDraft(key, "content-$key")

    /** Submits [request]'s records again; the result tells whether they were stored before. */
    private fun resubmit(db: SqliteDatabases, request: SourceImportRequest) =
        assertIs<SourceRecordSaveResult.Saved>(SourceRecordRepositoryImpl(db).save(request.source.source, request.source.records, USER_ID, TEST_HOUSEHOLD, request.access))

    private fun withDatabase(block: suspend (SqliteDatabases) -> Unit) = runBlocking {
        val path = Files.createTempFile("source-import", ".db")
        try {
            block(DatabaseFactory.init(path.toString()))
        }
        finally { Files.deleteIfExists(path) }
    }

    private companion object {
        val USER_ID = UserId("member-1")
        val OTHER_USER_ID = UserId("member-2")
        val USER = RegisteredUser(USER_ID, "김동훈")
        val OTHER_USER = RegisteredUser(OTHER_USER_ID, "홍승민")
        val OUTSIDER = RegisteredUser(UserId("member-3"), "이웃")
        val HOME = HouseholdId("household-1")
    }
}
