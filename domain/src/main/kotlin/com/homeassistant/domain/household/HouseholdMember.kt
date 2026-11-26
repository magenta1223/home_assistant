package com.homeassistant.domain.household

import com.homeassistant.domain.identity.RegisteredUser

/** [user] as a member of a household, with [role]. */
data class HouseholdMember(
    val user: RegisteredUser,
    val role: HouseholdRole,
)
