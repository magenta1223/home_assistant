package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.port.inbound.FailedImport
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.ImportBacklog
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.PermissionDeniedException
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_ADMIN_IMPORT_JOBS = "/api/admin/import-jobs"

/** Shows a household's admins how the imports its members submitted are going. */
fun Route.importBacklogRoutes(importBacklog: HouseholdImportBacklog) {
    get(ROUTE_ADMIN_IMPORT_JOBS) {
        val userId = call.authenticatedUserId()
        try {
            val backlog = withContext(Dispatchers.IO) { importBacklog.backlogOf(userId) }
            call.respond(HttpStatusCode.OK, backlog.toResponse())
        } catch (_: PermissionDeniedException) {
            call.respond(HttpStatusCode.Forbidden, mapOf("error" to "only a household admin may see the import status"))
        }
    }
}

private fun ImportBacklog.toResponse() = ImportBacklogResponse(
    pending = jobCounts[SourceImportJobStatus.PENDING] ?: 0,
    processing = jobCounts[SourceImportJobStatus.PROCESSING] ?: 0,
    failed = jobCounts[SourceImportJobStatus.FAILED] ?: 0,
    recentFailures = recentFailures.map { it.toResponse() },
)

private fun FailedImport.toResponse() = FailedImportResponse(sourceName, attempts, lastError, failedAt.toString())

@Serializable
private data class ImportBacklogResponse(
    val pending: Int,
    val processing: Int,
    val failed: Int,
    val recentFailures: List<FailedImportResponse>,
)

@Serializable
private data class FailedImportResponse(
    val sourceName: String,
    val attempts: Int,
    val lastError: String?,
    val failedAt: String,
)
