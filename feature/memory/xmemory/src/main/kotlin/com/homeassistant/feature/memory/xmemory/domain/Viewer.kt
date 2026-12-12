package com.homeassistant.feature.memory.xmemory.domain

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * [userId] viewing memory as a member of [household] now; [household] is null when they are in none, so they see only
 * the episodes that name them and what is built from those.
 */
data class Viewer(
    val userId: UserId,
    val household: HouseholdId?,
)
