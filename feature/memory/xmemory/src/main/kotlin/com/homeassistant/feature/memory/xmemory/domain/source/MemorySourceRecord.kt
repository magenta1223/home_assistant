package com.homeassistant.feature.memory.xmemory.domain.source

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId

/**
 * A stored source record memory reads: its [id], its [content], who may read it as [access] and the [household] it was
 * submitted in.
 */
data class MemorySourceRecord(
    val id: Int,
    val content: String,
    val access: AccessControl,
    val household: HouseholdId,
)
