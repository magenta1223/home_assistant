package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object ComponentAssignmentQueueTable : Table("component_assignment_queue") {
    val id = integer("id").autoIncrement()
    val episodeId = integer("episode_id").references(EpisodeTable.id).uniqueIndex()
    val status = text("status")
    val attempts = integer("attempts")
    val lastError = text("last_error").nullable()
    val updatedAt = long("updated_at")
    override val primaryKey = PrimaryKey(id)

    const val PENDING = "PENDING"
    const val PROCESSING = "PROCESSING"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}
