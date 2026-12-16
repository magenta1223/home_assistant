package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

/** How far xMemory's Episode extraction of each queued source record has come, with the source, submitter and recorded time it claims by. */
internal object SourceRecordExtractionTable : Table("xmemory_source_record_extractions") {
    val sourceRecordId = integer("source_record_id")
    val status = text("status")
    val attempts = integer("attempts")
    val claimId = text("claim_id").nullable()
    val lastError = text("last_error").nullable()
    val updatedAt = long("updated_at")
    val sourceType = text("source_type")
    val sourceName = text("source_name")
    val submittedBy = text("submitted_by")
    val recordedAt = long("recorded_at")
    override val primaryKey = PrimaryKey(sourceRecordId)

    init {
        index(false, claimId)
    }

    const val PENDING = "PENDING"
    const val PROCESSING = "PROCESSING"
    const val FAILED = "FAILED"
    const val EXTRACTED = "EXTRACTED"
}
