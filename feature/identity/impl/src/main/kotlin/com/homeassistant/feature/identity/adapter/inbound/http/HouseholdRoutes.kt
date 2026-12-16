package com.homeassistant.feature.identity.adapter.inbound.http

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.port.inbound.AlreadyInHouseholdException
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.InvalidInvitationException
import com.homeassistant.feature.identity.api.port.inbound.LastAdminException
import com.homeassistant.feature.identity.api.port.inbound.NotAHouseholdMemberException
import com.homeassistant.feature.identity.api.port.inbound.PendingInvitation
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_HOUSEHOLD = "/api/household"
internal const val ROUTE_HOUSEHOLD_MEMBERS = "/api/household/members"
internal const val ROUTE_HOUSEHOLD_MEMBER = "/api/household/members/{userId}"
internal const val ROUTE_HOUSEHOLD_MEMBER_ROLE = "/api/household/members/{userId}/role"
internal const val ROUTE_HOUSEHOLD_INVITATIONS = "/api/household/invitations"
internal const val ROUTE_HOUSEHOLD_INVITATION = "/api/household/invitations/{invitationId}"
internal const val ROUTE_HOUSEHOLD_JOIN = "/api/household/join"

/**
 * Lets the authenticated user create a household or join one with a code and see its members, and lets its admins
 * invite people with codes they can list and revoke, remove members, and change their roles.
 */
fun Route.householdRoutes(households: Households) {
    get(ROUTE_HOUSEHOLD_MEMBERS) {
        val userId = call.authenticatedUserId()
        val members = withContext(Dispatchers.IO) { households.membersOf(userId) }
        call.respond(HttpStatusCode.OK, members.toResponse())
    }
    post(ROUTE_HOUSEHOLD) {
        val userId = call.authenticatedUserId()
        try {
            val members = withContext(Dispatchers.IO) { households.create(userId) }
            call.respond(HttpStatusCode.Created, members.toResponse())
        } catch (error: AlreadyInHouseholdException) {
            call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
        }
    }
    post(ROUTE_HOUSEHOLD_INVITATIONS) {
        val userId = call.authenticatedUserId()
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
    get(ROUTE_HOUSEHOLD_INVITATIONS) {
        val userId = call.authenticatedUserId()
        try {
            val pending = withContext(Dispatchers.IO) { households.pendingInvitations(userId) }
            call.respond(HttpStatusCode.OK, PendingInvitationsResponse(pending.map { it.toResponse() }))
        } catch (_: PermissionDeniedException) {
            call.respondAdminOnly()
        }
    }
    delete(ROUTE_HOUSEHOLD_INVITATION) {
        val userId = call.authenticatedUserId()
        val invitationId = call.parameters.getOrFail("invitationId")
        try {
            withContext(Dispatchers.IO) { households.revokeInvitation(userId, invitationId) }
            call.respond(HttpStatusCode.NoContent)
        } catch (_: PermissionDeniedException) {
            call.respondAdminOnly()
        }
    }
    delete(ROUTE_HOUSEHOLD_MEMBER) {
        val userId = call.authenticatedUserId()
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
    put(ROUTE_HOUSEHOLD_MEMBER_ROLE) {
        val userId = call.authenticatedUserId()
        val memberId = UserId(call.parameters.getOrFail("userId"))
        val request = try {
            call.receive<HouseholdRoleRequest>()
        } catch (_: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "role must be ADMIN or MEMBER"))
            return@put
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
    post(ROUTE_HOUSEHOLD_JOIN) {
        val userId = call.authenticatedUserId()
        val request = try {
            call.receive<HouseholdJoinRequest>()
        } catch (_: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid request"))
            return@post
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
