package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.sourceimport.adapter.inbound.importBacklogRoutes
import com.homeassistant.feature.sourceimport.api.domain.SourceImportJobStatus
import com.homeassistant.feature.sourceimport.api.port.inbound.FailedImport
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.ImportBacklog
import com.homeassistant.feature.sourceimport.adapter.inbound.ROUTE_ADMIN_IMPORT_JOBS
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ImportBacklogRoutesTest {
    @Test
    fun `an admin reads the counts of unfinished jobs and the latest failures`() = testApplication {
        serveRoutes { ImportBacklog(mapOf(SourceImportJobStatus.FAILED to 2), listOf(FailedImport("홍승민", 3, "timeout", AT))) }

        val response = client.get(ROUTE_ADMIN_IMPORT_JOBS) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            JsonSerializer.json.parseToJsonElement(
                """{"pending":0,"processing":0,"failed":2,
                   "recentFailures":[{"sourceName":"홍승민","attempts":3,"lastError":"timeout","failedAt":"2026-11-25T00:00:00Z"}]}""",
            ),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `anyone but an admin is refused`() = testApplication {
        serveRoutes { throw PermissionDeniedException() }

        assertEquals(HttpStatusCode.Forbidden, client.get(ROUTE_ADMIN_IMPORT_JOBS) { bearerAuth(API_TOKEN) }.status)
    }

    private fun ApplicationTestBuilder.serveRoutes(backlog: HouseholdImportBacklog) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing {
                authenticate(*HTTP_AUTHENTICATION_NAMES) { importBacklogRoutes(backlog) }
            }
        }
    }

    private companion object {
        val OPERATOR = UserId("operator")
        val AT: Instant = Instant.parse("2026-11-25T00:00:00Z")
        const val API_TOKEN = "test-token"
    }
}
