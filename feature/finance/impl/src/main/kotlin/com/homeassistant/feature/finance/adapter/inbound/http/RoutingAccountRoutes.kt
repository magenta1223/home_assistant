package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_FINANCE_ROUTING_ACCOUNT = "/api/finance/routing-account"

/** Shows the authenticated user's routing account and stores the one they designate. */
fun Route.routingAccountRoutes(routingAccounts: RoutingAccounts) {
    get(ROUTE_FINANCE_ROUTING_ACCOUNT) {
        val userId = call.authenticatedUserId()
        val account = withContext(Dispatchers.IO) { routingAccounts.findOf(userId) }
        call.respond(HttpStatusCode.OK, DesignatedRoutingAccountMessage(account?.toMessage()))
    }
    put(ROUTE_FINANCE_ROUTING_ACCOUNT) {
        val userId = call.authenticatedUserId()
        val account = try {
            RoutingAccount(userId, call.receive<RoutingAccountMessage>().paymentMethod)
        } catch (error: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid request")))
            return@put
        }
        try {
            val designated = withContext(Dispatchers.IO) { routingAccounts.designate(account) }
            call.respond(HttpStatusCode.OK, designated.toMessage())
        } catch (error: UnknownPaymentMethodException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to error.message))
        }
    }
}

private fun RoutingAccount.toMessage() = RoutingAccountMessage(paymentMethod)

@Serializable
private data class DesignatedRoutingAccountMessage(val routingAccount: RoutingAccountMessage? = null)

@Serializable
private data class RoutingAccountMessage(val paymentMethod: String)
