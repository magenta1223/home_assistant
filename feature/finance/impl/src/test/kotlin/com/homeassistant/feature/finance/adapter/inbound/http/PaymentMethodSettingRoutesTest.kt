package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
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

class PaymentMethodSettingRoutesTest {
    @Test
    fun `payment method settings need an authenticated user`() = testApplication {
        configure(RecordingSettings())

        assertEquals(HttpStatusCode.Unauthorized, client.get(ROUTE_FINANCE_PAYMENT_METHODS).status)
    }

    @Test
    fun `the caller's payment methods are listed with their settings`() = testApplication {
        configure(RecordingSettings())

        val response = client.get(ROUTE_FINANCE_PAYMENT_METHODS) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertJson(
            """{"paymentMethods":[{"paymentMethod":"신용카드","shared":true,"alias":"식비"},
            {"paymentMethod":"체크카드","shared":false}]}""",
            response,
        )
    }

    @Test
    fun `the caller's choices are saved as theirs, with a blank alias meaning none`() = testApplication {
        val settings = RecordingSettings()
        configure(settings)

        val response = save("""{"paymentMethods":[{"paymentMethod":"신용카드","shared":true,"alias":"  "}]}""")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(listOf(PaymentMethodSetting(OPERATOR, "신용카드", shared = true, alias = null)), settings.saved)
        assertTrue(settings.designated.isEmpty())
    }

    @Test
    fun `the routing account the caller designates is saved as theirs with the choices`() = testApplication {
        val settings = RecordingSettings()
        configure(settings)

        val response = save(
            """{"paymentMethods":[{"paymentMethod":"신용카드","shared":true}],"routingAccount":{"paymentMethod":"체크카드"}}""",
        )

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(listOf(RoutingAccount(OPERATOR, "체크카드")), settings.designated)
    }

    @Test
    fun `an unknown payment method, a too long alias or a blank routing account is a bad request`() = testApplication {
        val settings = RecordingSettings()
        configure(settings)

        assertEquals(
            HttpStatusCode.BadRequest,
            save("""{"paymentMethods":[{"paymentMethod":"$UNKNOWN","shared":true}]}""").status,
        )
        assertEquals(
            HttpStatusCode.BadRequest,
            save("""{"paymentMethods":[{"paymentMethod":"신용카드","shared":true,"alias":"${"가".repeat(31)}"}]}""").status,
        )
        assertEquals(
            HttpStatusCode.BadRequest,
            save("""{"paymentMethods":[],"routingAccount":{"paymentMethod":" "}}""").status,
        )
        assertTrue(settings.saved.isEmpty())
    }

    private suspend fun ApplicationTestBuilder.save(body: String): HttpResponse =
        client.put(ROUTE_FINANCE_PAYMENT_METHODS) {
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

    private fun ApplicationTestBuilder.configure(settings: PaymentMethodSettings) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { paymentMethodSettingRoutes(settings) } }
        }
    }


    /** Lists two fixed payment methods, refuses [UNKNOWN], and keeps what it was asked to save. */
    private class RecordingSettings : PaymentMethodSettings {
        val saved = mutableListOf<PaymentMethodSetting>()
        val designated = mutableListOf<RoutingAccount>()

        override fun listOf(userId: UserId): List<PaymentMethodSetting> = listOf(
            PaymentMethodSetting(userId, "신용카드", shared = true, alias = "식비"),
            PaymentMethodSetting(userId, "체크카드", shared = false, alias = null),
        )

        override fun save(
            settings: List<PaymentMethodSetting>,
            routingAccount: RoutingAccount?,
        ): List<PaymentMethodSetting> {
            settings.firstOrNull { it.paymentMethod == UNKNOWN }?.let { throw UnknownPaymentMethodException(it.paymentMethod) }
            saved += settings
            routingAccount?.let { designated += it }
            return settings
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        const val UNKNOWN = "남의카드"
        val OPERATOR = UserId("operator")
    }
}

/** Every caller of these tests is in a household. */
