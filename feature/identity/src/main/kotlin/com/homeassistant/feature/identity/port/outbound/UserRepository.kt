package com.homeassistant.feature.identity.port.outbound

import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId

/** Stores users together with their password hashes, so a registration is never half done. */
interface UserRepository {
    /** The credential of the user whose display name is [name], or null. */
    fun findCredentialByName(name: String): StoredCredential?

    /**
     * Stores the user and its password hash in one write and returns the user.
     * @throws UserNameConflict when another user already has the display name.
     */
    fun save(registration: UserRegistration): RegisteredUser
}

data class UserRegistration(
    val user: RegisteredUser,
    val passwordHash: PasswordHash,
)

/** A [UserRegistration] whose display name another user already has. */
class UserNameConflict(displayName: String) : IllegalStateException("display name is taken: $displayName")

data class StoredCredential(
    val userId: UserId,
    val passwordHash: PasswordHash,
)
