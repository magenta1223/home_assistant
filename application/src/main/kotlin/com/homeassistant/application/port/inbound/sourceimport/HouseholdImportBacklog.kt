package com.homeassistant.application.port.inbound.sourceimport

import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.source.SourceImportJobStatus
import java.time.Instant

/** Shows a household's admins how the imports its members submitted are going. */
fun interface HouseholdImportBacklog {
    /**
     * How many import jobs the members of the household of [userId] submitted are pending, in progress or failed, and
     * the latest failures.
     *
     * @throws com.homeassistant.application.port.inbound.identity.PermissionDeniedException when [userId]'s role does
     * not grant seeing the sync status
     */
    fun backlogOf(userId: UserId): ImportBacklog
}

/** The number of jobs in each unfinished status, and the latest [recentFailures], newest first. */
data class ImportBacklog(
    val jobCounts: Map<SourceImportJobStatus, Int>,
    val recentFailures: List<FailedImport>,
)

/** An import of [sourceName] whose latest of [attempts] attempts failed with [lastError] at [failedAt]. */
data class FailedImport(
    val sourceName: String,
    val attempts: Int,
    val lastError: String?,
    val failedAt: Instant,
)
