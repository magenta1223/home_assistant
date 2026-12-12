package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.port.inbound.HouseholdInvitation
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.PendingInvitation
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.feature.sourceimport.domain.SourceRecord
import com.homeassistant.feature.sourceimport.domain.SourceReference
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJob
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportSubmission
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KnowledgeInjectionRoutesTest {
    @Test
    fun `authenticated import passes selected viewers as restricted source access`() = testApplication {
        val analysis = RecordingSourceImport()
        serveRoutes(analysis, MembersOnlyHouseholds { requester ->
            listOf(
                HouseholdMember(RegisteredUser(requester, "운영자"), HouseholdRole.ADMIN),
                HouseholdMember(RegisteredUser(UserId("member-1"), "첫째"), HouseholdRole.MEMBER),
                HouseholdMember(RegisteredUser(UserId("member-2"), "둘째"), HouseholdRole.MEMBER),
            )
        })

        val users = client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { bearerAuth(API_TOKEN) }
        val response = client.post(AppConfig.ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "sourceType":"TEXT",
                  "sourceName":"직접 입력",
                  "householdVisible":false,
                  "allowedUserIds":["member-1","member-2"],
                  "text":"현관 비밀번호는 매달 바뀐다"
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.OK, users.status)
        assertTrue(users.bodyAsText().contains("member-2"))
        assertTrue(users.bodyAsText().contains("둘째"))
        assertEquals(HttpStatusCode.Accepted, response.status)
        val captured = analysis.requests.single()
        assertEquals("operator", captured.userId)
        assertEquals(Visibility.RESTRICTED, captured.access.visibility)
        assertEquals(setOf("member-1", "member-2"), captured.access.allowedUserIds)
        assertEquals("text", captured.source.source.type)
    }

    @Test
    fun `import response returns the queued job and record counts`() = testApplication {
        serveRoutes(RecordingSourceImport())

        val response = client.post(AppConfig.ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "sourceType":"TEXT",
                  "sourceName":"직접 입력",
                  "householdVisible":true,
                  "text":"현관 비밀번호는 매달 바뀐다"
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.Accepted, response.status)
        assertEquals(
            Json.parseToJsonElement(
                """{
                  "jobId":7,
                  "importedRecordCount":1,
                  "alreadyStoredRecordCount":0,
                  "visibility":"HOUSEHOLD",
                  "allowedUserIds":[]
                }""",
            ),
            Json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `importing records that were all stored before answers conflict with the stored count`() = testApplication {
        serveRoutes(SourceImportService(AlreadyStoredSourceRecords(), UnusedJobQueue(), OperatorHousehold))

        val response = client.post(AppConfig.ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "sourceType":"TEXT",
                  "sourceName":"직접 입력",
                  "householdVisible":true,
                  "text":"현관 비밀번호는 매달 바뀐다"
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        assertEquals(
            Json.parseToJsonElement(
                """{
                  "error":"all source records were stored before",
                  "alreadyStoredRecordCount":1
                }""",
            ),
            Json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `household import cannot smuggle a restricted allow list`() = testApplication {
        serveRoutes(RecordingSourceImport())

        val response = client.post(AppConfig.ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "sourceType":"TEXT",
                  "sourceName":"invalid",
                  "householdVisible":true,
                  "allowedUserIds":["member-1"],
                  "text":"data"
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun `PDF reference can be submitted with direct text and keeps original bytes`() = testApplication {
        val analysis = RecordingSourceImport()
        serveRoutes(analysis)
        val original = "%PDF-reference".toByteArray()
        val encoded = java.util.Base64.getEncoder().encodeToString(original)

        val response = client.post(AppConfig.ROUTE_KNOWLEDGE_IMPORT_ANALYZE) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "sourceType":"TEXT",
                  "sourceName":"설명서",
                  "householdVisible":true,
                  "text":"설치 시 주의사항",
                  "reference":{
                    "fileName":"manual.pdf",
                    "mediaType":"application/pdf",
                    "contentBase64":"$encoded"
                  }
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.Accepted, response.status)
        val reference = analysis.requests.single().source.reference
        assertEquals("manual.pdf", reference?.fileName)
        assertContentEquals(original, reference?.bytes())
    }

    @Test
    fun `the submitter reads how the analysis job went`() = testApplication {
        serveRoutes(RecordingSourceImport())

        val response = client.get(jobRoute("7")) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            Json.parseToJsonElement("""{"jobId":7,"status":"COMPLETED","recordCount":2}"""),
            Json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `an analysis job the user did not submit is not found`() = testApplication {
        serveRoutes(RecordingSourceImport())

        assertEquals(HttpStatusCode.NotFound, client.get(jobRoute("8")) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get(jobRoute("latest")) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get(jobRoute("7")).status)
    }

    private class RecordingSourceImport : SourceImport {
        val requests = mutableListOf<SourceImportRequest>()

        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult {
            requests += request
            return SourceImportSubmissionResult(
                jobId = 7,
                importedRecordCount = request.source.records.size,
                alreadyStoredRecordCount = 0,
                visibility = request.access.visibility,
                allowedUserIds = request.access.allowedUserIds,
            )
        }

        override fun findJob(userId: String, jobId: Int): SourceImportJobReport? =
            SourceImportJobReport(jobId, SourceImportJobStatus.COMPLETED, recordCount = 2, lastError = null)
                .takeIf { userId == "operator" && jobId == 7 }
    }

    /** Source records that were all stored before, so the submission brings nothing new. */
    private class AlreadyStoredSourceRecords : SourceRecordRepository {
        override fun save(source: SourceDescriptor, records: List<SourceRecordDraft>, submittedBy: UserId, household: HouseholdId, access: AccessControl) =
            SourceRecordSaveResult.Saved(
                newRecords = emptyList(),
                alreadyStoredRecords = records.mapIndexed { index, draft -> SourceRecord(index + 1, draft.deduplicationKey, draft.content, access) },
            )

        override fun saveReference(reference: SourceReferenceDraft): SourceReference = error("no reference is submitted")

        override fun findReferenceContent(referenceId: Int): SourceReferenceDraft? = null

        override fun findByIds(ids: Collection<Int>) = error("a submission never reads stored records")
    }

    /** A job queue that a submission with nothing new never reaches. */
    private class UnusedJobQueue : SourceImportJobQueue {
        override fun enqueue(submission: SourceImportSubmission, now: Long): SourceImportJob = error("nothing is queued")

        override fun claimNext(now: Long, retryBefore: Long, staleProcessingBefore: Long, maxAttempts: Int): SourceImportJob? = null

        override fun markCompleted(jobId: Int, expectedAttempt: Int, recordCount: Int, now: Long) = false

        override fun markFailed(jobId: Int, expectedAttempt: Int, error: String, now: Long) = false

        override fun findRequestedBy(jobId: Int, userId: UserId): SourceImportJob? = null

        override fun findStatusCountsRequestedBy(requesters: Set<UserId>) = error("unused")

        override fun findRecentFailedRequestedBy(requesters: Set<UserId>, limit: Int) = error("unused")
    }

    /** An operator alone in a household, who may share knowledge with no one else. */
    private object OperatorHousehold : HouseholdMembers {
        override fun findMembersOf(userId: UserId): List<RegisteredUser> = listOf(RegisteredUser(userId, "운영자"))

        override fun findHouseholdOf(userId: UserId) = HouseholdId("household-1")
    }

    /** Serves the knowledge routes to a caller signed in with [API_TOKEN] as `operator`. */
    private fun ApplicationTestBuilder.serveRoutes(sourceImport: SourceImport, households: Households = MembersOnlyHouseholds()) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to UserId("operator"))) { null }
            routing {
                authenticate(*HTTP_AUTHENTICATION_NAMES) { knowledgeInjectionRoutes(sourceImport, households) }
            }
        }
    }

    /** Households that only answer who shares the caller's household. */
    private class MembersOnlyHouseholds(private val members: (UserId) -> List<HouseholdMember> = { emptyList() }) : Households {
        override fun membersOf(userId: UserId): List<HouseholdMember> = members(userId)
        override fun create(userId: UserId): List<HouseholdMember> = error("unused")
        override fun invite(userId: UserId): HouseholdInvitation = error("unused")
        override fun pendingInvitations(userId: UserId): List<PendingInvitation> = error("unused")
        override fun revokeInvitation(userId: UserId, invitationId: String) = error("unused")
        override fun join(userId: UserId, code: String): List<HouseholdMember> = error("unused")
        override fun removeMember(userId: UserId, memberId: UserId) = error("unused")
        override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) = error("unused")
    }

    private fun jobRoute(jobId: String) = AppConfig.ROUTE_KNOWLEDGE_IMPORT_JOB.replace("{jobId}", jobId)

    private companion object {
        const val API_TOKEN = "test-token"
    }
}
