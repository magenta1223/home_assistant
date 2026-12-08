package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedImportBacklog
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.adapter.inbound.common.UnusedPushSubscriptions
import com.homeassistant.adapter.inbound.common.UnusedRoutingAccounts
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MemberRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.RoutingFlowGroup
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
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
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FinanceRoutingFlowRoutesTest {
    @Test
    fun `an unauthenticated request is rejected`() = testApplication {
        val routingFlow = RecordingRoutingFlow()
        configure(routingFlow)

        val response = client.get("${AppConfig.ROUTE_FINANCE_ROUTING_FLOW}?month=2026-11&scope=mine")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(routingFlow.requests.isEmpty())
    }

    @Test
    fun `the household's routing flow is answered per member, naming each and marking one without an account`() =
        testApplication {
            val routingFlow = RecordingRoutingFlow()
            configure(routingFlow)

            val response = request("month=2026-11&scope=household")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(
                listOf(RoutingFlowRequest(OPERATOR.userId, YearMonth.of(2026, 11), SpendingScope.HOUSEHOLD)),
                routingFlow.requests,
            )
            assertEquals(
                JsonSerializer.json.parseToJsonElement(
                    """
                    {"month":"2026-11","scope":"household","members":["Alex","운영자"],"flows":[
                    {"owner":"Alex","incoming":[],"outgoing":[],"remaining":[]},
                    {"owner":"운영자","routingAccount":"가계부",
                    "incoming":[{"majorCategory":"급여","currency":"KRW","total":3000000,"count":1,"transactions":[
                    {"occurredAt":"2026-11-01T09:00","minorCategory":"월급","description":"회사","amount":3000000,
                    "currency":"KRW"}]}],
                    "outgoing":[{"majorCategory":"주거","currency":"KRW","total":-1000000,"count":1,"transactions":[
                    {"occurredAt":"2026-11-05T09:00","minorCategory":"월세","description":"집주인","amount":-1000000,
                    "currency":"KRW","memo":"11월분"}]}],
                    "remaining":[{"currency":"KRW","amount":2000000}]}]}
                    """.trimIndent(),
                ),
                JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
            )
        }

    @Test
    fun `a month or scope that cannot be read is a bad request`() = testApplication {
        val routingFlow = RecordingRoutingFlow()
        configure(routingFlow)

        for (query in listOf("scope=mine", "month=2026-13&scope=mine", "month=2026-11", "month=2026-11&scope=everyone")) {
            assertEquals(HttpStatusCode.BadRequest, request(query).status, query)
        }
        assertTrue(routingFlow.requests.isEmpty())
    }

    private fun ApplicationTestBuilder.configure(routingFlow: FindMonthlyRoutingFlow) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureRoutes(
                sourceImport = UnusedSourceImport,
                httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR.userId),
                findMonthlySpending = UnusedMonthlySpending,
                findMonthlyRoutingFlow = routingFlow,
                householdMembership = HouseholdMembershipCheck { true },
                households = FixedHouseholds(),
                authentication = UnusedAuthentication,
                importFinanceTransactions = UnusedFinanceImport,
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

    private suspend fun ApplicationTestBuilder.request(query: String): HttpResponse =
        client.get("${AppConfig.ROUTE_FINANCE_ROUTING_FLOW}?$query") { bearerAuth(API_TOKEN) }

    private object UnusedSourceImport : SourceImport {
        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult = error("unused")
        override fun findJob(userId: String, jobId: Int): SourceImportJobReport? = error("unused")
    }

    private data class RoutingFlowRequest(val userId: UserId, val month: YearMonth, val scope: SpendingScope)

    /** Answers Alex without a routing account and the operator with [SALARY] in and [RENT] out, keeping each request. */
    private class RecordingRoutingFlow : FindMonthlyRoutingFlow {
        val requests = mutableListOf<RoutingFlowRequest>()

        override fun find(userId: UserId, month: YearMonth, scope: SpendingScope): MonthlyRoutingFlow {
            requests += RoutingFlowRequest(userId, month, scope)
            return MonthlyRoutingFlow(
                month = month,
                scope = scope,
                members = listOf(PARTNER, OPERATOR),
                flows = listOf(
                    MemberRoutingFlow.Undesignated(PARTNER.userId),
                    MemberRoutingFlow.Designated(
                        ownerId = OPERATOR.userId,
                        accountName = "가계부",
                        incoming = listOf(RoutingFlowGroup("급여", "KRW", 3_000_000, 1, listOf(SALARY))),
                        outgoing = listOf(RoutingFlowGroup("주거", "KRW", -1_000_000, 1, listOf(RENT))),
                    ),
                ),
            )
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val OPERATOR = RegisteredUser(UserId("operator"), "운영자")
        val PARTNER = RegisteredUser(UserId("partner"), "Alex")
        val SALARY = FinanceTransaction(
            ownerId = OPERATOR.userId,
            occurredAt = LocalDateTime.of(2026, 11, 1, 9, 0),
            type = "수입",
            majorCategory = "급여",
            minorCategory = "월급",
            description = "회사",
            amount = 3_000_000,
            currency = "KRW",
            paymentMethod = "생활비통장",
            memo = null,
        )
        val RENT = SALARY.copy(
            occurredAt = LocalDateTime.of(2026, 11, 5, 9, 0),
            type = "이체",
            majorCategory = "주거",
            minorCategory = "월세",
            description = "집주인",
            amount = -1_000_000,
            memo = "11월분",
        )
    }
}
