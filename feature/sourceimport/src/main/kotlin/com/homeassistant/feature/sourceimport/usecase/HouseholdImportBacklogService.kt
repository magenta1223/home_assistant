package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.port.inbound.FailedImport
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.ImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportUnavailableException
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.PermissionPolicy
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.UserId
import java.time.Instant

/**
 * Shows a household's admins, as [permissions] tells, how the import jobs its members submitted are going; the members
 * come from [household].
 */
class HouseholdImportBacklogService(
    private val jobs: SourceImportJobQueue,
    private val household: HouseholdMembers,
    private val permissions: PermissionPolicy,
) : HouseholdImportBacklog {
    override fun backlogOf(userId: UserId): ImportBacklog {
        if (!permissions.canViewImportStatus(userId)) throw PermissionDeniedException()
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
