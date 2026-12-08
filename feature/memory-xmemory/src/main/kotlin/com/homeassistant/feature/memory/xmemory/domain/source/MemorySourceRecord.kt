package com.homeassistant.feature.memory.xmemory.domain.source

import com.homeassistant.sharedkernel.AccessControl

/** A stored source record memory reads: its [id], its [content] and who may read it as [access]. */
data class MemorySourceRecord(
    val id: Int,
    val content: String,
    val access: AccessControl,
)
