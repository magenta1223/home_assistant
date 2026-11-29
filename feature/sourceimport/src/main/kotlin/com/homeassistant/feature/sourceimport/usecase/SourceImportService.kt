package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.application.port.inbound.identity.PermissionDeniedException
import com.homeassistant.application.port.inbound.sourceimport.FailedImport
import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.ImportBacklog
import com.homeassistant.domain.household.Permission
import com.homeassistant.application.port.outbound.household.PermissionPolicy
import com.homeassistant.domain.source.SourceImportJobStatus
import java.time.Instant
import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.application.port.inbound.identity.UserAccessDeniedException
import com.homeassistant.application.port.inbound.sourceimport.DuplicateSourceRecordsException
import com.homeassistant.application.port.inbound.sourceimport.KnowledgeAudience
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportJobReport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportRequest
import com.homeassistant.application.port.inbound.sourceimport.SourceImportSubmissionResult
import com.homeassistant.application.port.inbound.sourceimport.SourceImportUnavailableException
import com.homeassistant.application.port.inbound.sourceimport.InvalidAllowedUsersException
import com.homeassistant.application.port.inbound.sourceimport.SourceAccessConflictException
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.application.port.outbound.household.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.application.port.outbound.identity.UserAccessPolicy
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.source.SourceDocumentDraft
import com.homeassistant.domain.source.SourceReference
import java.time.Clock

/**
 * Stores submitted source records and their reference, queues their import job and reports it back to the submitter.
 * Knowledge is shared only within the submitter's household as [household] tells it, and the household's admins, as
 * [permissions] tells, see how its members' imports are going.
 */
class SourceImportService(
    private val sourceRecords: SourceRecordRepository,
    private val jobs: SourceImportJobQueue,
    private val accessPolicy: UserAccessPolicy,
    private val household: HouseholdMembers,
    private val permissions: PermissionPolicy,
    private val clock: Clock = Clock.systemUTC(),
) : SourceImport, KnowledgeAudience, HouseholdImportBacklog {
    override fun submit(request: SourceImportRequest): SourceImportSubmissionResult {
        val userId = UserId(request.userId)
        requireAuthorized(userId)
        val household = household.findHouseholdOf(userId) ?: throw UserAccessDeniedException()
        requireAudienceIn(audienceOf(userId), request.access.allowedUserIds)
        val saved = saveSourceRecords(request.source, userId, household, request.access)
        requireSomethingNew(request.source, saved)
        val reference = request.source.reference?.let { reference ->
            rethrowAsUnavailable { sourceRecords.saveReference(reference) }
        }
        val job = enqueue(userId, household, request, saved, reference)
        return SourceImportSubmissionResult(
            jobId = job.id,
            importedRecordCount = saved.newRecords.size,
            alreadyStoredRecordCount = saved.alreadyStoredRecords.size,
            visibility = request.access.visibility,
            allowedUserIds = request.access.allowedUserIds,
        )
    }

    override fun audienceOf(userId: UserId): List<RegisteredUser> =
        rethrowAsUnavailable { household.findMembersOf(userId) }

    override fun backlogOf(userId: UserId): ImportBacklog {
        if (!permissions.isGranted(userId, Permission.VIEW_IMPORT_STATUS)) throw PermissionDeniedException()
        val members = household.findMembersOf(userId).mapTo(hashSetOf()) { it.userId }
        return rethrowAsUnavailable {
            ImportBacklog(
                jobCounts = jobs.findStatusCountsRequestedBy(members) - SourceImportJobStatus.COMPLETED,
                recentFailures = jobs.findRecentFailedRequestedBy(members, RECENT_FAILURE_LIMIT).map {
                    FailedImport(it.sourceName, it.attempts, it.lastError, Instant.ofEpochMilli(it.failedAt))
                },
            )
        }
    }

    override fun findJob(userId: String, jobId: Int): SourceImportJobReport? {
        val requester = UserId(userId)
        return rethrowAsUnavailable { jobs.findRequestedBy(jobId, requester) }?.toReport()
    }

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

    private fun requireAuthorized(userId: UserId) {
        if (!accessPolicy.isAuthorized(userId)) throw UserAccessDeniedException()
    }

    /** Rejects [userIds] that are not all in [audience]. */
    private fun requireAudienceIn(audience: List<RegisteredUser>, userIds: Set<String>) {
        val invalid = userIds - audience.mapTo(hashSetOf()) { it.userId.value }
        if (invalid.isNotEmpty()) throw InvalidAllowedUsersException(invalid)
    }

    private fun SourceImportJob.toReport() = SourceImportJobReport(id, status, recordCount, lastError)

    /** The result of [operation], rethrowing its failure as [SourceImportUnavailableException]. */
    private fun <T> rethrowAsUnavailable(operation: () -> T): T =
        try {
            operation()
        } catch (error: Exception) {
            throw SourceImportUnavailableException(error)
        }

    private companion object {
        const val RECENT_FAILURE_LIMIT = 20
    }
}
