package com.homeassistant.feature.memory.xmemory.domain.source

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor

/** The stored records of the source [descriptor] that memory reads, in recorded order. */
data class MemorySource(
    val descriptor: MemorySourceDescriptor,
    val records: List<MemorySourceRecord>,
)
