package com.homeassistant.feature.memory.api.domain

/** Names a source memory reads from: its import category [type] and its human-readable [name]. */
data class MemorySourceDescriptor(
    val type: String,
    val name: String,
)
