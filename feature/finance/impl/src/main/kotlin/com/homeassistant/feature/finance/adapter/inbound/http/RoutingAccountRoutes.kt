package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_FINANCE_ROUTING_ACCOUNT = "/api/finance/routing-account"

/** Shows the routing account the authenticated user designated. */
fun Route.routingAccountRoutes(routingAccounts: RoutingAccounts) {
    get(ROUTE_FINANCE_ROUTING_ACCOUNT) {
        val userId = call.authenticatedUserId()
        val account = withContext(Dispatchers.IO) { routingAccounts.findOf(userId) }
        call.respond(HttpStatusCode.OK, DesignatedRoutingAccountMessage(account?.toMessage()))
    }
}

private fun RoutingAccount.toMessage() = RoutingAccountMessage(paymentMethod)

@Serializable
private data class DesignatedRoutingAccountMessage(val routingAccount: RoutingAccountMessage? = null)

@Serializable
internal data class RoutingAccountMessage(val paymentMethod: String)
