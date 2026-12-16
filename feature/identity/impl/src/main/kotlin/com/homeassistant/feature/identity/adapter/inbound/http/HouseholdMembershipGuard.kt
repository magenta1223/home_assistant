package com.homeassistant.feature.identity.adapter.inbound.http

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.platform.web.HttpUserPrincipal
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Serves the routes [build] declares only to authenticated callers in a household, as [memberships] tells. */
fun Route.householdMembersOnly(memberships: HouseholdMemberships, build: Route.() -> Unit) {
    val guarded = createChild(HouseholdMembersSelector)
    guarded.install(HouseholdMembershipGuard) { this.memberships = memberships }
    guarded.build()
}

/** Answers 403 to a caller in no household. */
private suspend fun ApplicationCall.respondHouseholdRequired() =
    respond(HttpStatusCode.Forbidden, mapOf("error" to "household membership required"))

internal class HouseholdMembershipGuardConfig {
    lateinit var memberships: HouseholdMemberships
}

/** Checks, once authentication has resolved the caller, that the caller is in a household. */
private val HouseholdMembershipGuard =
    createRouteScopedPlugin("HouseholdMembershipGuard", ::HouseholdMembershipGuardConfig) {
        val memberships = pluginConfig.memberships
        on(AuthenticationChecked) { call ->
            val principal = call.principal<HttpUserPrincipal>() ?: return@on
            val inHousehold = withContext(Dispatchers.IO) { memberships.householdOf(principal.userId) != null }
            if (!inHousehold) call.respondHouseholdRequired()
        }
    }

/** Groups the guarded routes without adding a path segment. */
private object HouseholdMembersSelector : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int): RouteSelectorEvaluation =
        RouteSelectorEvaluation.Transparent

    override fun toString(): String = "(household members)"
}
