package com.homeassistant.app.services

import com.homeassistant.feature.identity.adapter.outbound.Pbkdf2PasswordHasher
import com.homeassistant.feature.identity.adapter.outbound.HouseholdInvitationRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.HouseholdMembershipRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.UserRepositoryImpl
import com.homeassistant.feature.identity.adapter.outbound.UserSessionRepositoryImpl
import com.homeassistant.feature.identity.usecase.HouseholdService
import com.homeassistant.feature.identity.usecase.UserAuthenticationService
import com.homeassistant.platform.persistence.SqliteDatabases

/** Assembles user registration, authentication, and households over [db]. */
internal class IdentityModule(db: SqliteDatabases) {
    /** Registers people and keeps them logged in with sessions. */
    val authentication = UserAuthenticationService(
        UserRepositoryImpl(db),
        UserSessionRepositoryImpl(db),
        Pbkdf2PasswordHasher(),
    )

    /** Forms households by invitation and tells whether someone is in one. */
    val households = HouseholdService(HouseholdMembershipRepositoryImpl(db), HouseholdInvitationRepositoryImpl(db), db)
}
