package com.homeassistant.feature.sourceimport.api.port.inbound

import com.homeassistant.feature.sourceimport.api.domain.SourceDocumentDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import java.time.Instant

data class SourceImportRequest(
    val userId: UserId,
    val source: SourceDocumentDraft,
    val access: AccessControl = AccessControl.HOUSEHOLD,
)

/** The queued import job [jobId] and what happened to the submitted records. */
data class SourceImportSubmissionResult(
    val jobId: Int,
    /** How many submitted records were stored now. */
    val importedRecordCount: Int,
    /** How many submitted records were stored before under the same deduplication key. */
    val alreadyStoredRecordCount: Int,
    val visibility: Visibility,
    val allowedUserIds: Set<String>,
)

/** How the submitted import job [jobId] of [sourceName] is going, as of its latest change at [updatedAt]. */
data class SourceImportJobReport(
    val jobId: Int,
    val sourceName: String,
    val status: SourceImportJobStatus,
    /** How many source records the job stored for memory updates; null until it completes. */
    val recordCount: Int?,
    /** Why the latest attempt failed; null when no attempt failed or the job completed. */
    val lastError: String?,
    val updatedAt: Instant,
)

class DuplicateSourceRecordsException(
    val sourceName: String,
    val recordCount: Int,
) : RuntimeException("All $recordCount source records were stored before: $sourceName")

class SourceImportUnavailableException(
    cause: Throwable,
) : RuntimeException("episode analysis is unavailable", cause)

class InvalidAllowedUsersException(
    val userIds: Set<String>,
) : RuntimeException("allowed users contain users outside the household")

class SourceAccessConflictException(
    val sourceName: String,
    val existingAccess: AccessControl,
) : RuntimeException("source already exists with a different audience: $sourceName")
