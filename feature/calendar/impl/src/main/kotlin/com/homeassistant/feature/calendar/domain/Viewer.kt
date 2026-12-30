package com.homeassistant.feature.calendar.domain

import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * [userId] viewing events as a member of [household] now; [household] is null when they are in none, so they see no
 * event.
 */
data class Viewer(
    val userId: UserId,
    val household: HouseholdId?,
)
