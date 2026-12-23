package com.homeassistant.feature.identity.adapter.inbound.http

import com.homeassistant.feature.identity.api.domain.Password
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.InvalidCredentialsException
import com.homeassistant.feature.identity.api.port.inbound.LoginSession
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.identity.api.port.inbound.UserNameTakenException
import com.homeassistant.platform.web.HTTP_SESSION_COOKIE
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The routes a person needs before having a session. */
fun Route.publicLoginRoutes(authentication: UserAuthentication) {
    post(HTTP_SIGNUP_ROUTE) {
        val request = call.receive<HttpCredentialsRequest>()
        try {
            val user = withContext(Dispatchers.IO) { authentication.signUp(request.name, request.password()) }
            call.respond(HttpStatusCode.Created, HttpUserResponse(user.userId.value, user.displayName))
        } catch (error: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid name or password")))
        } catch (error: UserNameTakenException) {
            call.respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
        }
    }
    post(HTTP_LOGIN_ROUTE) {
        val request = call.receive<HttpCredentialsRequest>()
        try {
            call.issueSessionCookie(withContext(Dispatchers.IO) { authentication.login(request.name, request.password()) })
            call.respond(HttpStatusCode.NoContent)
        } catch (_: IllegalArgumentException) {
            call.respondInvalidCredentials()
        } catch (_: InvalidCredentialsException) {
            call.respondInvalidCredentials()
        }
    }
    post(HTTP_LOGOUT_ROUTE) {
        call.request.cookies[HTTP_SESSION_COOKIE]?.let { sessionId ->
            withContext(Dispatchers.IO) { authentication.logout(sessionId) }
        }
        call.expireSessionCookie()
        call.respond(HttpStatusCode.NoContent)
    }
}

/** Tells an authenticated caller whether they may manage their household's members, as [memberships] grants. */
fun Route.sessionStatusRoute(memberships: HouseholdMemberships) {
    get(HTTP_SESSION_ROUTE) {
        val userId = call.authenticatedUserId()
        val canManageMembers = withContext(Dispatchers.IO) { memberships.isGranted(userId, Permission.MANAGE_MEMBERS) }
        call.respond(HttpStatusCode.OK, HttpSessionResponse(canManageMembers))
    }
}

private suspend fun ApplicationCall.respondInvalidCredentials() {
    respond(HttpStatusCode.Unauthorized, mapOf("error" to "name or password is incorrect"))
}

private fun ApplicationCall.issueSessionCookie(session: LoginSession) {
    appendSessionCookie(session.id, session.lifetime.seconds)
}

private fun ApplicationCall.expireSessionCookie() {
    appendSessionCookie("", 0)
}

private fun ApplicationCall.appendSessionCookie(value: String, maxAgeSeconds: Long) {
    response.cookies.append(
        name = HTTP_SESSION_COOKIE,
        value = value,
        maxAge = maxAgeSeconds,
        path = "/",
        secure = true,
        httpOnly = true,
        extensions = mapOf("SameSite" to "Strict"),
    )
}

@Serializable
private data class HttpCredentialsRequest(
    val name: String,
    val password: String,
) {
    fun password(): Password = Password(password)
}

@Serializable
private data class HttpUserResponse(
    val userId: String,
    val name: String,
)

@Serializable
private data class HttpSessionResponse(val canManageMembers: Boolean)

const val HTTP_SESSION_ROUTE = "/api/auth/session"
const val HTTP_SIGNUP_ROUTE = "/api/auth/signup"
const val HTTP_LOGIN_ROUTE = "/api/auth/login"
const val HTTP_LOGOUT_ROUTE = "/api/auth/logout"
