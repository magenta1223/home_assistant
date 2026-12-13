package com.homeassistant.feature.memory.api.domain

import com.homeassistant.sharedkernel.UserId

/** A source record newly stored at [recordedAt]: record [id] of [source], submitted by [submittedBy]. */
data class NewSourceRecord(
    val id: Int,
    val source: MemorySourceDescriptor,
    val submittedBy: UserId,
    val recordedAt: Long,
)
