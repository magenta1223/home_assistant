package com.homeassistant.feature.identity.api.domain

import com.homeassistant.sharedkernel.RegisteredUser

/** [user] as a member of a household, with [role]. */
data class HouseholdMember(
    val user: RegisteredUser,
    val role: HouseholdRole,
)
