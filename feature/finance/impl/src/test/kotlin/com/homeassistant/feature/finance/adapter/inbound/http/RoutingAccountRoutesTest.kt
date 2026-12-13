package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.adapter.inbound.routingAccountRoutes
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoutingAccountRoutesTest {
    @Test
    fun `the routing account needs an authenticated user`() = testApplication {
        configure(RecordingRoutingAccounts())

        assertEquals(HttpStatusCode.Unauthorized, client.get(AppConfig.ROUTE_FINANCE_ROUTING_ACCOUNT).status)
    }

    @Test
    fun `a caller who has designated none has no routing account`() = testApplication {
        configure(RecordingRoutingAccounts())

        val response = client.get(AppConfig.ROUTE_FINANCE_ROUTING_ACCOUNT) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertJson("{}", response)
    }

    @Test
    fun `the caller's designated payment method becomes their routing account`() = testApplication {
        val routingAccounts = RecordingRoutingAccounts()
        configure(routingAccounts)

        val response = designate("""{"paymentMethod":"생활비통장"}""")

        assertEquals(HttpStatusCode.OK, response.status)
        assertJson("""{"paymentMethod":"생활비통장"}""", response)
        assertJson(
            """{"routingAccount":{"paymentMethod":"생활비통장"}}""",
            client.get(AppConfig.ROUTE_FINANCE_ROUTING_ACCOUNT) { bearerAuth(API_TOKEN) },
        )
        assertEquals(listOf(RoutingAccount(OPERATOR, "생활비통장")), routingAccounts.designated)
    }

    @Test
    fun `an unknown or blank payment method is a bad request`() = testApplication {
        val routingAccounts = RecordingRoutingAccounts()
        configure(routingAccounts)

        assertEquals(HttpStatusCode.BadRequest, designate("""{"paymentMethod":"$UNKNOWN"}""").status)
        assertEquals(HttpStatusCode.BadRequest, designate("""{"paymentMethod":"  "}""").status)
        assertTrue(routingAccounts.designated.isEmpty())
    }

    private suspend fun ApplicationTestBuilder.designate(body: String): HttpResponse =
        client.put(AppConfig.ROUTE_FINANCE_ROUTING_ACCOUNT) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun assertJson(expected: String, response: HttpResponse) {
        assertEquals(
            JsonSerializer.json.parseToJsonElement(expected),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
    }

    private fun ApplicationTestBuilder.configure(routingAccounts: RoutingAccounts) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { routingAccountRoutes(routingAccounts) } }
        }
    }


    /** Refuses [UNKNOWN] and keeps every routing account it was asked to designate. */
    private class RecordingRoutingAccounts : RoutingAccounts {
        val designated = mutableListOf<RoutingAccount>()

        override fun findOf(userId: UserId): RoutingAccount? = designated.lastOrNull { it.ownerId == userId }

        override fun designate(account: RoutingAccount): RoutingAccount {
            if (account.paymentMethod == UNKNOWN) throw UnknownPaymentMethodException(account.paymentMethod)
            designated += account
            return account
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        const val UNKNOWN = "남의통장"
        val OPERATOR = UserId("operator")
    }
}
