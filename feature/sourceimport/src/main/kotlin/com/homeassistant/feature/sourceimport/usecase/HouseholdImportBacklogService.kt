package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.application.port.inbound.access.PermissionDeniedException
import com.homeassistant.application.port.inbound.sourceimport.FailedImport
import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.ImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.SourceImportUnavailableException
import com.homeassistant.application.port.outbound.household.HouseholdMembers
import com.homeassistant.application.port.outbound.household.PermissionPolicy
import com.homeassistant.domain.household.Permission
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.source.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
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
