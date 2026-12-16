package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object SourceReferenceTable : Table("source_references") {
    val id = integer("id").autoIncrement()
    val fileName = text("file_name")
    val mediaType = text("media_type")
    val size = integer("size")
    val sha256 = text("sha256").uniqueIndex()
    val content = blob("content")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(id)
}

internal object SourceRecordTable : Table("source_records") {
    val id = integer("id").autoIncrement()
    val sourceType = text("source_type")
    val sourceName = text("source_name")
    val content = text("content")
    val deduplicationKey = text("deduplication_key")
    val recordedAt = long("created_at")
    val submittedBy = text("submitted_by")
    val householdId = text("household_id")
    val visibility = text("visibility")
    val referenceId = integer("reference_id").references(SourceReferenceTable.id).nullable()
    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(sourceType, deduplicationKey)
        index(false, sourceType, sourceName)
    }
}

internal object SourceRecordViewerTable : Table("source_record_viewers") {
    val sourceRecordId = integer("source_record_id").references(SourceRecordTable.id)
    val userId = text("user_id")
    override val primaryKey = PrimaryKey(sourceRecordId, userId)

    init {
        index(false, userId, sourceRecordId)
    }
}
