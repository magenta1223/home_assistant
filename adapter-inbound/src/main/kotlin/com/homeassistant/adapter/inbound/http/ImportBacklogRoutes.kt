package com.homeassistant.adapter.inbound.http

import com.homeassistant.application.port.inbound.identity.PermissionDeniedException
import com.homeassistant.application.port.inbound.sourceimport.FailedImport
import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.ImportBacklog
import com.homeassistant.configuration.AppConfig
import com.homeassistant.domain.source.SourceImportJobStatus
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Shows a household's admins how the imports its members submitted are going. */
internal fun Route.importBacklogRoutes(importBacklog: HouseholdImportBacklog?) {
    get(AppConfig.ROUTE_ADMIN_IMPORT_JOBS) {
        val principal = call.principal<HttpUserPrincipal>()
        if (principal == null) {
            call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "authentication required"))
            return@get
        }
        if (importBacklog == null) {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "import backlog unavailable"))
            return@get
        }
        try {
            val backlog = withContext(Dispatchers.IO) { importBacklog.backlogOf(principal.userId) }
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
