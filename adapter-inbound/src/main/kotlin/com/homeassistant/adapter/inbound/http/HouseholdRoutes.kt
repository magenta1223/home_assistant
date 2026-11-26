package com.homeassistant.adapter.inbound.http

import com.homeassistant.application.port.inbound.identity.PermissionDeniedException
import com.homeassistant.application.port.inbound.household.AlreadyInHouseholdException
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.household.InvalidInvitationException
import com.homeassistant.application.port.inbound.household.PendingInvitation
import com.homeassistant.configuration.AppConfig
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.util.getOrFail
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Lets the authenticated user create a household or join one with a code and see its members, and lets its admins
 * issue, list and revoke the codes that invite people into it.
 */
internal fun Route.householdRoutes(households: Households?) {
    get(AppConfig.ROUTE_HOUSEHOLD_MEMBERS) {
        call.answerFor(households) { userId, available ->
            val members = withContext(Dispatchers.IO) { available.membersOf(userId) }
            call.respond(HttpStatusCode.OK, members.toResponse())
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD) {
        call.answerFor(households) { userId, available ->
            try {
                val members = withContext(Dispatchers.IO) { available.create(userId) }
                call.respond(HttpStatusCode.Created, members.toResponse())
            } catch (error: AlreadyInHouseholdException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) {
        call.answerFor(households) { userId, available ->
            try {
                val invitation = withContext(Dispatchers.IO) { available.invite(userId) }
                call.respond(
                    HttpStatusCode.Created,
                    HouseholdInvitationResponse(invitation.invitationId, invitation.code, invitation.expiresAt.toString()),
                )
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            }
        }
    }
    get(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) {
        call.answerFor(households) { userId, available ->
            try {
                val pending = withContext(Dispatchers.IO) { available.pendingInvitations(userId) }
                call.respond(HttpStatusCode.OK, PendingInvitationsResponse(pending.map { it.toResponse() }))
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            }
        }
    }
    delete(AppConfig.ROUTE_HOUSEHOLD_INVITATION) {
        call.answerFor(households) { userId, available ->
            val invitationId = call.parameters.getOrFail("invitationId")
            try {
                withContext(Dispatchers.IO) { available.revokeInvitation(userId, invitationId) }
                call.respond(HttpStatusCode.NoContent)
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            }
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD_JOIN) {
        call.answerFor(households) { userId, available ->
            val request = try {
                call.receive<HouseholdJoinRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid request"))
                return@answerFor
            }
            try {
                val members = withContext(Dispatchers.IO) { available.join(userId, request.code) }
                call.respond(HttpStatusCode.OK, members.toResponse())
            } catch (error: InvalidInvitationException) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to error.message))
            } catch (error: AlreadyInHouseholdException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
}

/** Runs [answer] for the authenticated caller; answers 401 without a caller and 503 without [households]. */
private suspend fun ApplicationCall.answerFor(
    households: Households?,
    answer: suspend (UserId, Households) -> Unit,
) {
    val principal = principal<HttpUserPrincipal>()
    when {
        principal == null -> respond(HttpStatusCode.Unauthorized, mapOf("error" to "authentication required"))
        households == null -> respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "households unavailable"))
        else -> answer(principal.userId, households)
    }
}

/** Answers 403 to a caller who is not an admin of a household. */
private suspend fun ApplicationCall.respondAdminOnly() =
    respond(HttpStatusCode.Forbidden, mapOf("error" to "only a household admin may manage the household"))

private fun List<RegisteredUser>.toResponse() = HouseholdMembersResponse(map { it.displayName })

private fun PendingInvitation.toResponse() = PendingInvitationResponse(invitationId, invitedBy, expiresAt.toString())

@Serializable
private data class HouseholdMembersResponse(val members: List<String>)

@Serializable
private data class HouseholdInvitationResponse(val invitationId: String, val code: String, val expiresAt: String)

@Serializable
private data class PendingInvitationsResponse(val invitations: List<PendingInvitationResponse>)

@Serializable
private data class PendingInvitationResponse(val invitationId: String, val invitedBy: String, val expiresAt: String)

@Serializable
private data class HouseholdJoinRequest(val code: String)
