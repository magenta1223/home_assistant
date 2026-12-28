package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.feature.sourceimport.api.domain.SourceDocumentDraft
import com.homeassistant.feature.sourceimport.api.port.inbound.DuplicateSourceRecordsException
import com.homeassistant.feature.sourceimport.api.port.inbound.InvalidAllowedUsersException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAccessConflictException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportUnavailableException
import com.homeassistant.feature.sourceimport.collaborator.IMPORT_JOBS
import com.homeassistant.feature.sourceimport.domain.SourceReference
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.RecentImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserAccessDeniedException
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant

/**
 * Stores submitted source records and their reference, queues their import job and reports the latest jobs to their
 * submitter, whose open pages are told of a new job through [publishLiveUpdate].
 * Knowledge is shared only within the submitter's household as [household] tells it.
 */
class SourceImportService(
    private val sourceRecords: SourceRecordRepository,
    private val jobs: SourceImportJobQueue,
    private val household: HouseholdMembers,
    private val publishLiveUpdate: PublishLiveUpdate,
    private val clock: Clock = Clock.systemUTC(),
) : SourceImport {
    override fun submit(request: SourceImportRequest): SourceImportSubmissionResult {
        val userId = request.userId
        val household = household.findHouseholdOf(userId) ?: throw UserAccessDeniedException()
        requireAudienceIn(audienceOf(userId), request.access.allowedUserIds)
        val saved = saveSourceRecords(request.source, userId, household, request.access)
        requireSomethingNew(request.source, saved)
        val reference = request.source.reference?.let { reference ->
            rethrowAsUnavailable { sourceRecords.saveReference(reference) }
        }
        val job = enqueue(userId, household, request, saved, reference)
        publishLiveUpdate.publish(IMPORT_JOBS, setOf(userId))
        return SourceImportSubmissionResult(
            jobId = job.id,
            importedRecordCount = saved.newRecords.size,
            alreadyStoredRecordCount = saved.alreadyStoredRecords.size,
            visibility = request.access.visibility,
            allowedUserIds = request.access.allowedUserIds,
        )
    }

    private fun audienceOf(userId: UserId): List<RegisteredUser> =
        rethrowAsUnavailable { household.findMembersOf(userId) }

    override fun findRecentJobs(userId: UserId): List<SourceImportJobReport> =
        rethrowAsUnavailable { jobs.findRecentRequestedBy(userId, RECENT_JOB_LIMIT) }.map { it.toReport() }

    /** Saves [source]'s records as [submittedBy]'s in [household], reporting an access conflict apart from an unavailable store. */
    private fun saveSourceRecords(
        source: SourceDocumentDraft,
        submittedBy: UserId,
        household: HouseholdId,
        access: AccessControl,
    ): SourceRecordSaveResult.Saved =
        when (val result = rethrowAsUnavailable { sourceRecords.save(source.source, source.records, submittedBy, household, access) }) {
            is SourceRecordSaveResult.Saved -> result
            is SourceRecordSaveResult.AccessConflict ->
                throw SourceAccessConflictException(source.source.name, result.existingAccess)
        }

    /** Rejects a submission whose every record was stored before and that brings no reference to interpret. */
    private fun requireSomethingNew(source: SourceDocumentDraft, saved: SourceRecordSaveResult.Saved) {
        if (saved.newRecords.isEmpty() && source.records.isNotEmpty() && source.reference == null) {
            throw DuplicateSourceRecordsException(source.source.name, saved.alreadyStoredRecords.size)
        }
    }

    /** Queues the import of [saved]'s new records and the stored [reference] for [requestedBy] in [household]. */
    private fun enqueue(
        requestedBy: UserId,
        household: HouseholdId,
        request: SourceImportRequest,
        saved: SourceRecordSaveResult.Saved,
        reference: SourceReference?,
    ): SourceImportJob {
        val submission = SourceImportSubmission(
            requestedBy = requestedBy,
            household = household,
            source = request.source.source,
            sourceRecordIds = saved.newRecords.map { it.id },
            referenceId = reference?.id,
            access = request.access,
        )
        return rethrowAsUnavailable { jobs.enqueue(submission, clock.millis()) }
    }

    /** Rejects [userIds] that are not all in [audience]. */
    private fun requireAudienceIn(audience: List<RegisteredUser>, userIds: Set<String>) {
        val invalid = userIds - audience.mapTo(hashSetOf()) { it.userId.value }
        if (invalid.isNotEmpty()) throw InvalidAllowedUsersException(invalid)
    }

    private fun RecentImportJob.toReport() =
        SourceImportJobReport(id, sourceName, status, recordCount, lastError, Instant.ofEpochMilli(updatedAt))

    /** The result of [operation], rethrowing its failure as [SourceImportUnavailableException]. */
    private fun <T> rethrowAsUnavailable(operation: () -> T): T =
        try {
            operation()
        } catch (error: Exception) {
            throw SourceImportUnavailableException(error)
        }

    private companion object {
        const val RECENT_JOB_LIMIT = 10
    }
}
