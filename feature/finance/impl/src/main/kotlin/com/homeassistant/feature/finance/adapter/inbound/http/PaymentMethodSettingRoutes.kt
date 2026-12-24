package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_FINANCE_PAYMENT_METHODS = "/api/finance/payment-methods"

/**
 * Lists the authenticated user's payment methods with whether their household sees each and its alias, and stores
 * the user's choices together with the routing account they designate; without one, the routing account stays.
 */
fun Route.paymentMethodSettingRoutes(paymentMethodSettings: PaymentMethodSettings) {
    get(ROUTE_FINANCE_PAYMENT_METHODS) {
        val userId = call.authenticatedUserId()
        val settings = withContext(Dispatchers.IO) { paymentMethodSettings.listOf(userId) }
        call.respond(HttpStatusCode.OK, PaymentMethodSettingsMessage(settings.map { it.toMessage() }))
    }
    put(ROUTE_FINANCE_PAYMENT_METHODS) {
        val userId = call.authenticatedUserId()
        val (settings, routingAccount) = try {
            val request = call.receive<SavePaymentMethodSettingsRequest>()
            request.paymentMethods.map { it.toSetting(userId) } to
                request.routingAccount?.let { RoutingAccount(userId, it.paymentMethod) }
        } catch (error: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid request")))
            return@put
        }
        try {
            val saved = withContext(Dispatchers.IO) { paymentMethodSettings.save(settings, routingAccount) }
            call.respond(HttpStatusCode.OK, PaymentMethodSettingsMessage(saved.map { it.toMessage() }))
        } catch (error: UnknownPaymentMethodException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to error.message))
        }
    }
}

private fun PaymentMethodSetting.toMessage() = PaymentMethodSettingMessage(paymentMethod, shared, alias)

@Serializable
private data class PaymentMethodSettingsMessage(val paymentMethods: List<PaymentMethodSettingMessage>)

@Serializable
private data class SavePaymentMethodSettingsRequest(
    val paymentMethods: List<PaymentMethodSettingMessage>,
    val routingAccount: RoutingAccountMessage? = null,
)

@Serializable
private data class PaymentMethodSettingMessage(
    val paymentMethod: String,
    val shared: Boolean,
    val alias: String? = null,
) {
    /** The setting of [ownerId]; an alias of only spaces means no alias. */
    fun toSetting(ownerId: UserId) =
        PaymentMethodSetting(ownerId, paymentMethod, shared, alias?.trim()?.ifEmpty { null })
}
