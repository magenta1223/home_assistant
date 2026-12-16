package com.homeassistant.platform.web

import com.homeassistant.platform.config.Env
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.auth.AuthScheme
import io.ktor.http.auth.HttpAuthHeader
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.Principal
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.security.MessageDigest

private const val HTTP_API_KEY_AUTH_NAME = "http-api-key"
private const val HTTP_SESSION_AUTH_NAME = "http-session"
private const val ENV_VAR_HTTP_MEMBER_API_KEYS_JSON = "HTTP_MEMBER_API_KEYS_JSON"

/** The cookie that carries a signed-in person's session id. */
const val HTTP_SESSION_COOKIE = "__Host-home-second-brain-session"

/** The authentication providers of a protected route: machines use API keys, people use session cookies. */
val HTTP_AUTHENTICATION_NAMES = arrayOf(HTTP_API_KEY_AUTH_NAME, HTTP_SESSION_AUTH_NAME)

/** The user a protected call was authenticated as. */
data class HttpUserPrincipal(
    val userId: UserId,
) : Principal

/** The user that authentication resolved for this call; only a route inside an `authenticate` block may ask. */
fun ApplicationCall.authenticatedUserId(): UserId =
    checkNotNull(principal<HttpUserPrincipal>()) { "The route is outside an authenticate block" }.userId

@Serializable
private data class HttpMemberApiKeyConfig(
    val userId: String,
    val token: String,
)

/** The machine clients allowed to call the API with a Bearer key, keyed by the key's hash. */
object HttpApiKeyConfig {
    fun fromEnv(
        readEnv: (String) -> String? = { Env[it] },
    ): Map<String, UserId> {
        val raw = readEnv(ENV_VAR_HTTP_MEMBER_API_KEYS_JSON)
            ?.takeIf(String::isNotBlank)
            ?: return emptyMap()
        return fromJson(raw)
    }

    fun fromJson(raw: String): Map<String, UserId> {
        val records = JsonSerializer.json.decodeFromString<List<HttpMemberApiKeyConfig>>(raw)
        require(records.isNotEmpty()) { "HTTP_MEMBER_API_KEYS_JSON must not be empty" }

        val userIds = mutableSetOf<String>()
        val tokenHashes = mutableSetOf<String>()
        return records.associate { record ->
            val userId = UserId(record.userId)
            val token = record.token.trim()
            require(token.isNotBlank()) { "HTTP API token must not be blank" }
            require(userIds.add(userId.value)) { "Duplicate HTTP API userId: ${userId.value}" }
            val tokenHash = sha256(token)
            require(tokenHashes.add(tokenHash)) { "Duplicate HTTP API token" }
            tokenHash to userId
        }
    }

    /** The key a Bearer [token] is looked up by in the map [fromJson] builds. */
    fun hash(token: String): String = sha256(token)

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

/**
 * Installs Bearer API key and session cookie authentication; a protected route accepts either. [resolveSession] gives
 * the user a session id belongs to, or null when the session is unknown or expired.
 */
fun Application.configureHttpAuthentication(
    apiKeyUsers: Map<String, UserId>,
    resolveSession: (sessionId: String) -> UserId?,
) {
    install(Authentication) {
        bearer(HTTP_API_KEY_AUTH_NAME) {
            authenticate { credential ->
                apiKeyUsers[HttpApiKeyConfig.hash(credential.token)]
                    ?.let(::HttpUserPrincipal)
            }
        }
        bearer(HTTP_SESSION_AUTH_NAME) {
            authHeader { call ->
                call.request.cookies[HTTP_SESSION_COOKIE]
                    ?.let { HttpAuthHeader.Single(AuthScheme.Bearer, it) }
            }
            authenticate { credential ->
                withContext(Dispatchers.IO) { resolveSession(credential.token) }
                    ?.let(::HttpUserPrincipal)
            }
        }
    }
}
