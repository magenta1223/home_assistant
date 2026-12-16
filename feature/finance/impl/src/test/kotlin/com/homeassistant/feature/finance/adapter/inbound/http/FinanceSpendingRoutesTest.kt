package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.adapter.inbound.financeSpendingRoutes
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.MonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.SpendingGroup
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.adapter.inbound.ROUTE_FINANCE_SPENDING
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

class FinanceSpendingRoutesTest {
    @Test
    fun `an unauthenticated request is rejected`() = testApplication {
        val spending = RecordingSpending()
        configure(spending)

        val response = client.get("${ROUTE_FINANCE_SPENDING}?month=2026-11&by=category&scope=mine")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(spending.requests.isEmpty())
    }

    @Test
    fun `the household's monthly spending is answered by grouping, naming each owner`() = testApplication {
        val spending = RecordingSpending()
        configure(spending)

        val response = request("month=2026-11&by=paymentMethod&scope=household")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            listOf(SpendingRequest(UserId("operator"), YearMonth.of(2026, 11), PAYMENT_METHOD, SpendingScope.HOUSEHOLD)),
            spending.requests,
        )
        assertEquals(
            JsonSerializer.json.parseToJsonElement(
                """
                {"month":"2026-11","by":"paymentMethod","scope":"household","members":["운영자"],
                "groups":[{"name":"신용카드","currency":"KRW","total":-8000,
                "count":1,"transactions":[{"owner":"운영자","occurredAt":"2026-11-03T12:30:15","majorCategory":"식비",
                "minorCategory":"한식","description":"김밥천국","amount":-8000,"currency":"KRW",
                "paymentMethod":"식비 카드"}]}]}
                """.trimIndent(),
            ),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `a month, grouping or scope that cannot be read is a bad request`() = testApplication {
        val spending = RecordingSpending()
        configure(spending)

        for (query in listOf(
            "by=category&scope=mine",
            "month=2026-13&by=category&scope=mine",
            "month=2026-11&scope=mine",
            "month=2026-11&by=merchant&scope=mine",
            "month=2026-11&by=category",
            "month=2026-11&by=category&scope=everyone",
        )) {
            assertEquals(HttpStatusCode.BadRequest, request(query).status, query)
        }
        assertTrue(spending.requests.isEmpty())
    }

    private fun ApplicationTestBuilder.configure(spending: FindMonthlySpending) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to UserId("operator"))) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { financeSpendingRoutes(spending) } }
        }
    }

    private suspend fun ApplicationTestBuilder.request(query: String): HttpResponse =
        client.get("${ROUTE_FINANCE_SPENDING}?$query") { bearerAuth(API_TOKEN) }


    private data class SpendingRequest(
        val userId: UserId,
        val month: YearMonth,
        val grouping: SpendingGrouping,
        val scope: SpendingScope,
    )

    /** Answers one group holding [LUNCH] of the operator and keeps what it was asked for. */
    private class RecordingSpending : FindMonthlySpending {
        val requests = mutableListOf<SpendingRequest>()

        override fun find(
            userId: UserId,
            month: YearMonth,
            grouping: SpendingGrouping,
            scope: SpendingScope,
        ): MonthlySpending {
            requests += SpendingRequest(userId, month, grouping, scope)
            val group = SpendingGroup("신용카드", "KRW", -8_000, 1, listOf(SpendingTransaction(LUNCH, "식비 카드")))
            val operator = RegisteredUser(UserId("operator"), "운영자")
            return MonthlySpending(month, grouping, scope, listOf(operator), listOf(group))
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val PAYMENT_METHOD = SpendingGrouping.PAYMENT_METHOD
        val LUNCH = FinanceTransaction(
            ownerId = UserId("operator"),
            occurredAt = LocalDateTime.of(2026, 11, 3, 12, 30, 15),
            type = "지출",
            majorCategory = "식비",
            minorCategory = "한식",
            description = "김밥천국",
            amount = -8_000,
            currency = "KRW",
            paymentMethod = "신용카드",
            memo = null,
        )
    }
}

/** Every caller of these tests is in a household. */
