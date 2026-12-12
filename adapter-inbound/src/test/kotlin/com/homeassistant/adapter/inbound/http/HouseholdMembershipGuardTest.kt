package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedImportBacklog
import com.homeassistant.adapter.inbound.common.UnusedMonthlyRoutingFlow
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.adapter.inbound.common.UnusedPushSubscriptions
import com.homeassistant.adapter.inbound.common.UnusedRoutingAccounts
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.feature.identity.adapter.inbound.http.HTTP_SESSION_ROUTE
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class HouseholdMembershipGuardTest {
    private val householdMembers = mutableSetOf<UserId>()

    @Test
    fun `a caller in no household is refused every household feature`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.Forbidden, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, ask().status)
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("${AppConfig.ROUTE_FINANCE_SPENDING}?month=2026-11") { bearerAuth(API_TOKEN) }.status,
        )
    }

    @Test
    fun `a caller who joins a household is served`() = testApplication {
        serveRoutes()

        householdMembers += OPERATOR

        assertEquals(HttpStatusCode.OK, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `the session check is served without a household`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.NoContent, client.get(HTTP_SESSION_ROUTE) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `an unauthenticated caller is still answered 401`() = testApplication {
        serveRoutes()

        assertEquals(HttpStatusCode.Unauthorized, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS).status)
    }

    private suspend fun ApplicationTestBuilder.ask() = client.post(AppConfig.ROUTE_EPISODE_CONVERSATION) {
        bearerAuth(API_TOKEN)
        contentType(ContentType.Application.Json)
        setBody("""{"question":"현관 비밀번호는?"}""")
    }

    private fun ApplicationTestBuilder.serveRoutes() {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureRoutes(
                sourceImport = UnusedSourceImport,
                householdMembership = { it in householdMembers },
                httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR),
                households = FixedHouseholds { listOf(HouseholdMember(RegisteredUser(it, "운영자"), HouseholdRole.ADMIN)) },
                authentication = UnusedAuthentication,
                importFinanceTransactions = UnusedFinanceImport,
                findMonthlySpending = UnusedMonthlySpending,
                findMonthlyRoutingFlow = UnusedMonthlyRoutingFlow,
                paymentMethodSettings = UnusedPaymentMethodSettings,
                routingAccounts = UnusedRoutingAccounts,
                importBacklog = UnusedImportBacklog,
                chat = UnusedChat,
                contextAccess = UnusedContextAccess,
                searchMemory = UnusedSearchMemory,
                findTransactions = UnusedFindTransactions,
                todos = UnusedTodos,
                pushSubscriptions = UnusedPushSubscriptions,
            )
        }
    }

    private object UnusedSourceImport : SourceImport {
        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult = error("unused")
        override fun findJob(userId: String, jobId: Int): SourceImportJobReport? = error("unused")
    }

    private companion object {
        val OPERATOR = UserId("operator")
        const val API_TOKEN = "test-token"
    }
}
