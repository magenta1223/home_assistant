package com.homeassistant.feature.identity.api.port.inbound

import com.homeassistant.feature.identity.api.domain.Password
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.Duration

/** Registers people by name and password and keeps them logged in with sessions. */
interface UserAuthentication {
    /**
     * Registers a new user.
     *
     * @throws UserNameTakenException when the name is in use
     */
    fun signUp(name: String, password: Password): RegisteredUser

    /**
     * Starts a session for the user with this name and password.
     *
     * @throws InvalidCredentialsException when they do not match
     */
    fun login(name: String, password: Password): LoginSession

    /** Ends the session. An unknown session is already ended. */
    fun logout(sessionId: String)

    /** Returns the user of a session that has not expired, or null when there is none. */
    fun resolveSession(sessionId: String): UserId?
}

/** A started session. [id] is the secret the client presents; only its hash is stored. */
data class LoginSession(
    val id: String,
    val lifetime: Duration,
)

class UserNameTakenException(
    name: String,
) : RuntimeException("user name is already in use: $name")

class InvalidCredentialsException : RuntimeException("name or password is incorrect")
