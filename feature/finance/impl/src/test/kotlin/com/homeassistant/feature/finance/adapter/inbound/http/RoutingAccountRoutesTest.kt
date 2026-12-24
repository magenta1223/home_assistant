package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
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
import kotlin.test.Test
import kotlin.test.assertEquals

class RoutingAccountRoutesTest {
    @Test
    fun `the routing account needs an authenticated user`() = testApplication {
        configure(StoredRoutingAccounts(RoutingAccount(OPERATOR, "생활비통장")))

        assertEquals(HttpStatusCode.Unauthorized, client.get(ROUTE_FINANCE_ROUTING_ACCOUNT).status)
    }

    @Test
    fun `the caller sees the routing account they designated, or none`() = testApplication {
        configure(StoredRoutingAccounts(RoutingAccount(OPERATOR, "생활비통장")))

        assertJson("""{"routingAccount":{"paymentMethod":"생활비통장"}}""", routingAccountSeenWith(API_TOKEN))
        assertJson("{}", routingAccountSeenWith(OTHER_API_TOKEN))
    }

    private suspend fun ApplicationTestBuilder.routingAccountSeenWith(token: String): HttpResponse =
        client.get(ROUTE_FINANCE_ROUTING_ACCOUNT) { bearerAuth(token) }

    private suspend fun assertJson(expected: String, response: HttpResponse) {
        assertEquals(
            JsonSerializer.json.parseToJsonElement(expected),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
    }

    private fun ApplicationTestBuilder.configure(routingAccounts: RoutingAccounts) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(
                mapOf(
                    HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR,
                    HttpApiKeyConfig.hash(OTHER_API_TOKEN) to UserId("other"),
                ),
            ) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { routingAccountRoutes(routingAccounts) } }
        }
    }

    /** Knows only the routing account [designated]. */
    private class StoredRoutingAccounts(private val designated: RoutingAccount) : RoutingAccounts {
        override fun findOf(userId: UserId): RoutingAccount? = designated.takeIf { it.ownerId == userId }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        const val OTHER_API_TOKEN = "other-test-token"
        val OPERATOR = UserId("operator")
    }
}
