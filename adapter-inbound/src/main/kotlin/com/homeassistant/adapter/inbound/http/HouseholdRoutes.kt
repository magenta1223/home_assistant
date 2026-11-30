package com.homeassistant.adapter.inbound.http

import com.homeassistant.application.port.inbound.access.PermissionDeniedException
import com.homeassistant.application.port.inbound.household.LastAdminException
import com.homeassistant.application.port.inbound.household.NotAHouseholdMemberException
import com.homeassistant.domain.household.HouseholdMember
import com.homeassistant.domain.household.HouseholdRole
import io.ktor.server.routing.put
import com.homeassistant.application.port.inbound.household.AlreadyInHouseholdException
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.household.InvalidInvitationException
import com.homeassistant.application.port.inbound.household.PendingInvitation
import com.homeassistant.configuration.AppConfig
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
 * invite people with codes they can list and revoke, remove members, and change their roles.
 */
internal fun Route.householdRoutes(households: Households) {
    get(AppConfig.ROUTE_HOUSEHOLD_MEMBERS) {
        call.answerFor { userId ->
            val members = withContext(Dispatchers.IO) { households.membersOf(userId) }
            call.respond(HttpStatusCode.OK, members.toResponse())
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD) {
        call.answerFor { userId ->
            try {
                val members = withContext(Dispatchers.IO) { households.create(userId) }
                call.respond(HttpStatusCode.Created, members.toResponse())
            } catch (error: AlreadyInHouseholdException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) {
        call.answerFor { userId ->
            try {
                val invitation = withContext(Dispatchers.IO) { households.invite(userId) }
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
        call.answerFor { userId ->
            try {
                val pending = withContext(Dispatchers.IO) { households.pendingInvitations(userId) }
                call.respond(HttpStatusCode.OK, PendingInvitationsResponse(pending.map { it.toResponse() }))
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            }
        }
    }
    delete(AppConfig.ROUTE_HOUSEHOLD_INVITATION) {
        call.answerFor { userId ->
            val invitationId = call.parameters.getOrFail("invitationId")
            try {
                withContext(Dispatchers.IO) { households.revokeInvitation(userId, invitationId) }
                call.respond(HttpStatusCode.NoContent)
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            }
        }
    }
    delete(AppConfig.ROUTE_HOUSEHOLD_MEMBER) {
        call.answerFor { userId ->
            val memberId = UserId(call.parameters.getOrFail("userId"))
            try {
                withContext(Dispatchers.IO) { households.removeMember(userId, memberId) }
                call.respond(HttpStatusCode.NoContent)
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            } catch (error: LastAdminException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
    put(AppConfig.ROUTE_HOUSEHOLD_MEMBER_ROLE) {
        call.answerFor { userId ->
            val memberId = UserId(call.parameters.getOrFail("userId"))
            val request = try {
                call.receive<HouseholdRoleRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "role must be ADMIN or MEMBER"))
                return@answerFor
            }
            try {
                withContext(Dispatchers.IO) { households.changeRole(userId, memberId, request.role) }
                call.respond(HttpStatusCode.NoContent)
            } catch (_: PermissionDeniedException) {
                call.respondAdminOnly()
            } catch (error: NotAHouseholdMemberException) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to error.message))
            } catch (error: LastAdminException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
    post(AppConfig.ROUTE_HOUSEHOLD_JOIN) {
        call.answerFor { userId ->
            val request = try {
                call.receive<HouseholdJoinRequest>()
            } catch (_: Exception) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid request"))
                return@answerFor
            }
            try {
                val members = withContext(Dispatchers.IO) { households.join(userId, request.code) }
                call.respond(HttpStatusCode.OK, members.toResponse())
            } catch (error: InvalidInvitationException) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to error.message))
            } catch (error: AlreadyInHouseholdException) {
                call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
            }
        }
    }
}

/** Runs [answer] for the authenticated caller; answers 401 without a caller. */
private suspend fun ApplicationCall.answerFor(answer: suspend (UserId) -> Unit) {
    val principal = principal<HttpUserPrincipal>()
    if (principal == null) {
        respond(HttpStatusCode.Unauthorized, mapOf("error" to "authentication required"))
        return
    }
    answer(principal.userId)
}

/** Answers 403 to a caller who is not an admin of a household. */
private suspend fun ApplicationCall.respondAdminOnly() =
    respond(HttpStatusCode.Forbidden, mapOf("error" to "only a household admin may manage the household"))

private fun List<HouseholdMember>.toResponse() =
    HouseholdMembersResponse(map { HouseholdMemberResponse(it.user.userId.value, it.user.displayName, it.role) })

private fun PendingInvitation.toResponse() = PendingInvitationResponse(invitationId, invitedBy, expiresAt.toString())

@Serializable
private data class HouseholdMembersResponse(val members: List<HouseholdMemberResponse>)

@Serializable
private data class HouseholdMemberResponse(val userId: String, val name: String, val role: HouseholdRole)

@Serializable
private data class HouseholdRoleRequest(val role: HouseholdRole)

@Serializable
private data class HouseholdInvitationResponse(val invitationId: String, val code: String, val expiresAt: String)

@Serializable
private data class PendingInvitationsResponse(val invitations: List<PendingInvitationResponse>)

@Serializable
private data class PendingInvitationResponse(val invitationId: String, val invitedBy: String, val expiresAt: String)

@Serializable
private data class HouseholdJoinRequest(val code: String)
