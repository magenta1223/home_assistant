package com.homeassistant.feature.identity.usecase

import com.homeassistant.feature.identity.api.domain.Password
import com.homeassistant.feature.identity.api.port.inbound.InvalidCredentialsException
import com.homeassistant.feature.identity.api.port.inbound.LoginSession
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.identity.api.port.inbound.UserNameTakenException
import com.homeassistant.feature.identity.collaborator.secretHash
import com.homeassistant.feature.identity.port.outbound.PasswordHasher
import com.homeassistant.feature.identity.port.outbound.StoredSession
import com.homeassistant.feature.identity.port.outbound.UserNameConflict
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.feature.identity.port.outbound.UserSessionRepository
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.UUID

/** Orchestrates registration and login over the user, session and hashing ports. */
class UserAuthenticationService(
    private val users: UserRepository,
    private val sessions: UserSessionRepository,
    private val hasher: PasswordHasher,
    private val clock: () -> Long = System::currentTimeMillis,
) : UserAuthentication {
    override fun signUp(name: String, password: Password): RegisteredUser {
        val user = RegisteredUser(UserId("member-${UUID.randomUUID()}"), name.trim())
        return runCatching { users.save(UserRegistration(user, hasher.hash(password))) }.fold(
            onSuccess = { it },
            onFailure = { error ->
                if (error !is UserNameConflict) throw error
                throw UserNameTakenException(user.displayName)
            },
        )
    }

    override fun login(name: String, password: Password): LoginSession {
        val credential = users.findCredentialByName(name.trim())
            ?.takeIf { hasher.matches(password, it.passwordHash) }
            ?: throw InvalidCredentialsException()
        val now = clock()
        sessions.deleteExpiredBy(now)
        val sessionId = newSessionId()
        sessions.save(StoredSession(secretHash(sessionId), credential.userId, now + SESSION_LIFETIME.toMillis()))
        return LoginSession(sessionId, SESSION_LIFETIME)
    }

    override fun logout(sessionId: String) = sessions.deleteByIdHash(secretHash(sessionId))

    override fun resolveSession(sessionId: String): UserId? = sessions.findUnexpired(secretHash(sessionId), clock())?.userId

    private fun newSessionId(): String {
        val bytes = ByteArray(SESSION_ID_BYTES).also(SecureRandom()::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private companion object {
        val SESSION_LIFETIME: Duration = Duration.ofDays(90)
        const val SESSION_ID_BYTES = 32
    }
}
