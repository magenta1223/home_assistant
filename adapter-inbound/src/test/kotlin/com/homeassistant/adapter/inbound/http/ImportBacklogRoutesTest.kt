package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.UnusedPushSubscriptions
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedMonthlyRoutingFlow
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.adapter.inbound.common.UnusedRoutingAccounts
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.access.PermissionDeniedException
import com.homeassistant.application.port.inbound.sourceimport.FailedImport
import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.ImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportJobReport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportRequest
import com.homeassistant.application.port.inbound.sourceimport.SourceImportSubmissionResult
import com.homeassistant.configuration.AppConfig
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.source.SourceImportJobStatus
import com.homeassistant.infrastructure.serialization.JsonSerializer
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ImportBacklogRoutesTest {
    @Test
    fun `an admin reads the counts of unfinished jobs and the latest failures`() = testApplication {
        serveRoutes { ImportBacklog(mapOf(SourceImportJobStatus.FAILED to 2), listOf(FailedImport("홍승민", 3, "timeout", AT))) }

        val response = client.get(AppConfig.ROUTE_ADMIN_IMPORT_JOBS) { bearerAuth(API_TOKEN) }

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

        assertEquals(HttpStatusCode.Forbidden, client.get(AppConfig.ROUTE_ADMIN_IMPORT_JOBS) { bearerAuth(API_TOKEN) }.status)
    }

    private fun ApplicationTestBuilder.serveRoutes(backlog: HouseholdImportBacklog) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureRoutes(
                sourceImport = UnusedSourceImport,
                householdMembership = { true },
                httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR),
                importBacklog = backlog,
                chat = UnusedChat,
                contextAccess = UnusedContextAccess,
                searchMemory = UnusedSearchMemory,
                findTransactions = UnusedFindTransactions,
                todos = UnusedTodos,
                pushSubscriptions = UnusedPushSubscriptions,
                households = FixedHouseholds(),
                authentication = UnusedAuthentication,
                importFinanceTransactions = UnusedFinanceImport,
                findMonthlySpending = UnusedMonthlySpending,
                findMonthlyRoutingFlow = UnusedMonthlyRoutingFlow,
                paymentMethodSettings = UnusedPaymentMethodSettings,
                routingAccounts = UnusedRoutingAccounts,
            )
        }
    }

    private object UnusedSourceImport : SourceImport {
        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult = error("unused")
        override fun findJob(userId: String, jobId: Int): SourceImportJobReport? = error("unused")
    }

    private companion object {
        val OPERATOR = UserId("operator")
        val AT: Instant = Instant.parse("2026-11-25T00:00:00Z")
        const val API_TOKEN = "test-token"
    }
}
