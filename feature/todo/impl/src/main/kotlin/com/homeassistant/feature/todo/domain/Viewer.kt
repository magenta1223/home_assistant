package com.homeassistant.feature.todo.domain

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * [userId] viewing todos as a member of [household] now; [household] is null when they are in none, so they see no
 * todo.
 */
data class Viewer(
    val userId: UserId,
    val household: HouseholdId?,
)
