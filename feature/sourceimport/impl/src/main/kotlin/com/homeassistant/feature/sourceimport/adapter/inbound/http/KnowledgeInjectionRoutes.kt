package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.sourceimport.adapter.inbound.http.parser.KakaoExportParser
import com.homeassistant.feature.sourceimport.adapter.inbound.http.parser.PlainTextSourceParser
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceDocumentDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.api.port.inbound.DuplicateSourceRecordsException
import com.homeassistant.feature.sourceimport.api.port.inbound.InvalidAllowedUsersException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceAccessConflictException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportUnavailableException
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserAccessDeniedException
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.Base64

internal const val ROUTE_KNOWLEDGE_IMPORT_ANALYZE = "/api/knowledge/import/analyze"
internal const val ROUTE_KNOWLEDGE_IMPORT_JOBS = "/api/knowledge/import/jobs"

/** Lets a household member submit what they know for the members they choose, and see how their latest imports go. */
fun Route.knowledgeInjectionRoutes(sourceImport: SourceImport) {
    post(ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
        val userId = call.authenticatedUserId()
        val request = call.receive<KnowledgeImportRequest>()
        val sourceName = request.sourceName.trim()
        val text = request.text.trim()
        if (sourceName.isEmpty() || (text.isEmpty() && request.reference == null)) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "sourceName and text or reference are required"))
            return@post
        }

        val access = try {
            accessOf(request.householdVisible, request.allowedUserIds)
        } catch (error: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid audience")))
            return@post
        }

        val source = try {
            val reference = request.reference?.toSourceReference()
            when (request.sourceType) {
                KnowledgeSourceType.KAKAO -> {
                    require(reference == null) { "KAKAO does not accept PDF or image references" }
                    KakaoExportParser.parse(sourceName, text)
                }
                KnowledgeSourceType.TEXT -> {
                    val parsed = if (text.isEmpty()) {
                        SourceDocumentDraft(SourceDescriptor("text", sourceName), emptyList())
                    } else {
                        PlainTextSourceParser.parse(sourceName, text)
                    }
                    parsed.copy(reference = reference)
                }
            }
        } catch (error: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid source data")))
            return@post
        }
        if (source.records.isEmpty() && source.reference == null) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "no source records were found"))
            return@post
        }

        try {
            val submitted = withContext(Dispatchers.IO) {
                sourceImport.submit(
                    SourceImportRequest(
                        userId = userId,
                        source = source,
                        access = access,
                    ),
                )
            }
            call.respond(HttpStatusCode.Accepted, submitted.toResponse())
        } catch (error: DuplicateSourceRecordsException) {
            call.respond(
                HttpStatusCode.Conflict,
                AlreadyStoredResponse(
                    error = "all source records were stored before",
                    alreadyStoredRecordCount = error.recordCount,
                ),
            )
        } catch (error: SourceAccessConflictException) {
            call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
        } catch (error: InvalidAllowedUsersException) {
            call.respond(
                HttpStatusCode.BadRequest,
                mapOf("error" to error.message, "userIds" to error.userIds.sorted()),
            )
        } catch (error: SourceImportUnavailableException) {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to error.message))
        } catch (_: UserAccessDeniedException) {
            call.respond(HttpStatusCode.Forbidden, mapOf("error" to "user access denied"))
        }
    }

    get(ROUTE_KNOWLEDGE_IMPORT_JOBS) {
        val userId = call.authenticatedUserId()
        try {
            val jobs = withContext(Dispatchers.IO) { sourceImport.findRecentJobs(userId) }
            call.respond(HttpStatusCode.OK, jobs.map { it.toResponse() })
        } catch (error: SourceImportUnavailableException) {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to error.message))
        }
    }
}

/**
 * The audience a request names; throws [IllegalArgumentException] when it names both the household and members, or no
 * one.
 */
internal fun accessOf(householdVisible: Boolean, allowedUserIds: Set<String>): AccessControl =
    if (householdVisible) {
        require(allowedUserIds.isEmpty()) { "householdVisible must not include allowedUserIds" }
        AccessControl.HOUSEHOLD
    } else {
        AccessControl.restricted(allowedUserIds.map(::UserId))
    }

@Serializable
internal data class KnowledgeImportRequest(
    val sourceType: KnowledgeSourceType,
    val sourceName: String,
    val householdVisible: Boolean,
    val allowedUserIds: Set<String> = emptySet(),
    val text: String = "",
    val reference: KnowledgeReferenceRequest? = null,
)

@Serializable
internal data class KnowledgeReferenceRequest(
    val fileName: String,
    val mediaType: String,
    val contentBase64: String,
) {
    fun toSourceReference(): SourceReferenceDraft {
        require(contentBase64.length <= MAX_BASE64_LENGTH) { "reference must be 20MB or smaller" }
        val content = try {
            Base64.getDecoder().decode(contentBase64)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("reference contentBase64 is invalid", error)
        }
        val declaredMediaType = mediaType.substringBefore(';').trim().lowercase()
        val normalizedMediaType = declaredMediaType.takeIf { it in SUPPORTED_MEDIA_TYPES }
            ?: inferMediaType(fileName)
        require(normalizedMediaType in SUPPORTED_MEDIA_TYPES) {
            "only PDF, PNG, JPEG, and WebP references are supported"
        }
        return SourceReferenceDraft(fileName.trim(), normalizedMediaType, content)
    }

    private fun inferMediaType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> ""
    }

    private companion object {
        const val MAX_BASE64_LENGTH = ((SourceReferenceDraft.MAX_BYTES + 2) / 3) * 4
        val SUPPORTED_MEDIA_TYPES = setOf("application/pdf", "image/png", "image/jpeg", "image/webp")
    }
}

@Serializable
internal enum class KnowledgeSourceType { KAKAO, TEXT }

@Serializable
private data class KnowledgeImportResponse(
    val jobId: Int,
    val importedRecordCount: Int,
    val alreadyStoredRecordCount: Int,
    val visibility: Visibility,
    val allowedUserIds: Set<String>,
)

@Serializable
private data class AlreadyStoredResponse(
    val error: String,
    val alreadyStoredRecordCount: Int,
)

@Serializable
private data class KnowledgeImportJobResponse(
    val jobId: Int,
    val sourceName: String,
    val status: SourceImportJobStatus,
    val recordCount: Int?,
    val lastError: String?,
    val updatedAt: String,
)

private fun SourceImportJobReport.toResponse() = KnowledgeImportJobResponse(
    jobId = jobId,
    sourceName = sourceName,
    status = status,
    recordCount = recordCount,
    lastError = lastError,
    updatedAt = updatedAt.toString(),
)

private fun SourceImportSubmissionResult.toResponse() = KnowledgeImportResponse(
    jobId = jobId,
    importedRecordCount = importedRecordCount,
    alreadyStoredRecordCount = alreadyStoredRecordCount,
    visibility = visibility,
    allowedUserIds = allowedUserIds,
)
