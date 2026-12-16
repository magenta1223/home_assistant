package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object SourceImportJobTable : Table("source_import_jobs") {
    val id = integer("id").autoIncrement()
    val requestedByUserId = text("requested_by_user_id")
    val householdId = text("household_id")
    val sourceType = text("source_type")
    val sourceName = text("source_name")
    val referenceId = integer("reference_id").references(SourceReferenceTable.id).nullable()
    val visibility = text("visibility")
    val status = text("status")
    val attempts = integer("attempts")
    val recordCount = integer("record_count").nullable()
    val lastError = text("last_error").nullable()
    val updatedAt = long("updated_at")
    override val primaryKey = PrimaryKey(id)
}

internal object SourceImportJobRecordTable : Table("source_import_job_records") {
    val jobId = integer("job_id").references(SourceImportJobTable.id)
    val sourceRecordId = integer("source_record_id").references(SourceRecordTable.id)
    override val primaryKey = PrimaryKey(jobId, sourceRecordId)
}

internal object SourceImportJobViewerTable : Table("source_import_job_viewers") {
    val jobId = integer("job_id").references(SourceImportJobTable.id)
    val userId = text("user_id")
    override val primaryKey = PrimaryKey(jobId, userId)
}
