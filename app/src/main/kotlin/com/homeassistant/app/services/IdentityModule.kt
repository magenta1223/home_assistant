package com.homeassistant.app.services

import com.homeassistant.adapter.outbound.identity.Pbkdf2PasswordHasher
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.identity.usecase.HouseholdService
import com.homeassistant.feature.identity.usecase.UserAuthenticationService

/** Assembles user registration, authentication, and households. */
internal class IdentityModule(repositories: RepositoryStores) {
    /** Registers people and keeps them logged in with sessions. */
    val authentication = UserAuthenticationService(
        repositories.users,
        repositories.userSessions,
        Pbkdf2PasswordHasher(),
    )

    /** Forms households by invitation and tells whether someone is in one. */
    val households = HouseholdService(repositories.households)
}
