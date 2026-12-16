package com.homeassistant.feature.memory.xmemory.domain.source

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * A stored source record memory reads: its [id], its [content], who may read it as [access], the [household] it was
 * submitted in, its [source], who [submittedBy] it, and when it came to be as [recordedAt] in epoch milliseconds.
 */
data class MemorySourceRecord(
    val id: Int,
    val content: String,
    val access: AccessControl,
    val household: HouseholdId,
    val source: MemorySourceDescriptor,
    val submittedBy: UserId,
    val recordedAt: Long,
)
