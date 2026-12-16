package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MemberRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.MonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.RoutingFlowGroup
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.collections.get

internal const val ROUTE_FINANCE_ROUTING_FLOW = "/api/finance/routing-flow"

/**
 * Answers how money flowed in the `month` query parameter (`yyyy-MM`) through the routing account of the authenticated
 * user (`scope=mine`) or of each member of their household (`scope=household`): what came in and what went out by major
 * category, and what is left. A member who has designated no routing account comes without one, and in the household
 * scope each flow names its owner.
 */
fun Route.financeRoutingFlowRoutes(findMonthlyRoutingFlow: FindMonthlyRoutingFlow) {
    get(ROUTE_FINANCE_ROUTING_FLOW) {
        val userId = call.authenticatedUserId()
        val month = call.request.queryParameters["month"]?.let(::yearMonthOrNull)
        if (month == null) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "month must be yyyy-MM"))
            return@get
        }
        val scope = SCOPES[call.request.queryParameters["scope"]]
        if (scope == null) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "scope must be one of ${SCOPES.keys.joinToString()}"))
            return@get
        }
        val flow = withContext(Dispatchers.IO) { findMonthlyRoutingFlow.find(userId, month, scope) }
        call.respond(HttpStatusCode.OK, flow.toResponse())
    }
}

private fun MonthlyRoutingFlow.toResponse(): MonthlyRoutingFlowResponse {
    val memberNames = members.associate { it.userId to it.displayName }
    return MonthlyRoutingFlowResponse(
        month = month.toString(),
        scope = SCOPES.entries.single { it.value == scope }.key,
        members = members.map { it.displayName },
        flows = flows.map { it.toResponse(memberNames) },
    )
}

private fun MemberRoutingFlow.toResponse(memberNames: Map<UserId, String>): MemberRoutingFlowResponse =
    when (this) {
        is MemberRoutingFlow.Undesignated -> MemberRoutingFlowResponse(owner = memberNames[ownerId])
        is MemberRoutingFlow.Designated -> MemberRoutingFlowResponse(
            owner = memberNames[ownerId],
            routingAccount = accountName,
            incoming = incoming.map { it.toResponse() },
            outgoing = outgoing.map { it.toResponse() },
            remaining = remaining.map { (currency, amount) -> RemainingResponse(currency, amount) },
        )
    }

private fun RoutingFlowGroup.toResponse() = RoutingFlowGroupResponse(
    majorCategory = majorCategory,
    currency = currency,
    total = total,
    count = count,
    transactions = transactions.map { it.toResponse() },
)

private fun FinanceTransaction.toResponse() = RoutingFlowTransactionResponse(
    occurredAt = occurredAt.toString(),
    minorCategory = minorCategory,
    description = description,
    amount = amount,
    currency = currency,
    memo = memo,
)

@Serializable
private data class MonthlyRoutingFlowResponse(
    val month: String,
    val scope: String,
    val members: List<String>,
    val flows: List<MemberRoutingFlowResponse>,
)

/** A member's flow; [routingAccount] is absent when the member has designated none. */
@Serializable
private data class MemberRoutingFlowResponse(
    val owner: String?,
    val routingAccount: String? = null,
    val incoming: List<RoutingFlowGroupResponse> = emptyList(),
    val outgoing: List<RoutingFlowGroupResponse> = emptyList(),
    val remaining: List<RemainingResponse> = emptyList(),
)

@Serializable
private data class RoutingFlowGroupResponse(
    val majorCategory: String,
    val currency: String,
    val total: Long,
    val count: Int,
    val transactions: List<RoutingFlowTransactionResponse>,
)

@Serializable
private data class RoutingFlowTransactionResponse(
    val occurredAt: String,
    val minorCategory: String,
    val description: String,
    val amount: Long,
    val currency: String,
    val memo: String?,
)

@Serializable
private data class RemainingResponse(val currency: String, val amount: Long)
