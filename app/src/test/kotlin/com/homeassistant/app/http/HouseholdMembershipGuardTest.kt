package com.homeassistant.app.http

import com.homeassistant.app.serveAppRoutes
import com.homeassistant.feature.identity.adapter.inbound.http.HTTP_SESSION_ROUTE
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class HouseholdMembershipGuardTest {
    private val householdMembers = mutableSetOf<UserId>()

    @Test
    fun `a caller in no household is refused every household feature`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.Forbidden, client.get(IMPORT_JOBS_ROUTE) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, ask().status)
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/api/finance/spending?month=2026-11") { bearerAuth(API_TOKEN) }.status,
        )
    }

    @Test
    fun `a caller in no household hears of no change of any household`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.Forbidden, client.get("/api/live-updates") { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `a caller who joins a household is served`() = testApplication {
        serveRoutes()

        householdMembers += OPERATOR

        assertEquals(HttpStatusCode.OK, client.get(IMPORT_JOBS_ROUTE) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `the session check is served without a household`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.OK, client.get(HTTP_SESSION_ROUTE) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `an unauthenticated caller is still answered 401`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.Unauthorized, client.get(IMPORT_JOBS_ROUTE).status)
    }

    private suspend fun ApplicationTestBuilder.ask() = client.post("/api/episode/conversation") {
        bearerAuth(API_TOKEN)
        contentType(ContentType.Application.Json)
        setBody("""{"question":"현관 비밀번호는?"}""")
    }

    private fun ApplicationTestBuilder.serveRoutes() {
        application {
            serveAppRoutes(
                sourceImport = EmptySourceImport,
                householdMemberships = FixedHouseholdMemberships { it in householdMembers },
                httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR),
            )
        }
    }

    /** A source import nobody has submitted to yet. */
    private object EmptySourceImport : SourceImport {
        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult = error("unused")
        override fun findRecentJobs(userId: UserId): List<SourceImportJobReport> = emptyList()
    }

    /** Puts the users [isMember] accepts in one household, none of them granted anything. */
    private class FixedHouseholdMemberships(private val isMember: (UserId) -> Boolean) : HouseholdMemberships {
        override fun householdOf(userId: UserId): HouseholdId? =
            if (isMember(userId)) HouseholdId("household") else null

        override fun isGranted(userId: UserId, permission: Permission): Boolean = false
    }

    private companion object {
        val OPERATOR = UserId("operator")
        const val API_TOKEN = "test-token"
        const val IMPORT_JOBS_ROUTE = "/api/knowledge/import/jobs"
    }
}
