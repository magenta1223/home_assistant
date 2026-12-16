package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.adapter.inbound.financeRoutingFlowRoutes
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MemberRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.RoutingFlowGroup
import com.homeassistant.feature.finance.adapter.inbound.ROUTE_FINANCE_ROUTING_FLOW
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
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

        val response = client.get("${ROUTE_FINANCE_ROUTING_FLOW}?month=2026-11&scope=mine")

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
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR.userId)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { financeRoutingFlowRoutes(routingFlow) } }
        }
    }

    private suspend fun ApplicationTestBuilder.request(query: String): HttpResponse =
        client.get("${ROUTE_FINANCE_ROUTING_FLOW}?$query") { bearerAuth(API_TOKEN) }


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
