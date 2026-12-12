package com.homeassistant.adapter.outbound.persistence.repo.source

import com.homeassistant.adapter.outbound.persistence.db.tables.SourceRecordTable
import com.homeassistant.adapter.outbound.persistence.db.tables.SourceRecordViewerTable
import com.homeassistant.adapter.outbound.persistence.db.tables.SourceReferenceTable
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceReferenceDraft
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.feature.sourceimport.domain.SourceRecord
import com.homeassistant.feature.sourceimport.domain.SourceReference
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.statements.api.ExposedBlob

internal class SourceRecordRepositoryImpl(private val db: SqliteDatabases) : SourceRecordRepository {

    override fun save(
        source: SourceDescriptor,
        records: List<SourceRecordDraft>,
        submittedBy: UserId,
        household: HouseholdId,
        access: AccessControl,
    ): SourceRecordSaveResult = db.write {
        val drafts = records.distinctBy { it.deduplicationKey }
        val stored = drafts.associate { it.deduplicationKey to findStored(source, it.deduplicationKey) }
        stored.values.filterNotNull().firstOrNull { it.access != access }
            ?.let { return@write SourceRecordSaveResult.AccessConflict(it.access) }

        SourceRecordSaveResult.Saved(
            newRecords = drafts.filter { stored.getValue(it.deduplicationKey) == null }
                .map { insert(source, it, submittedBy, household, access) },
            alreadyStoredRecords = stored.values.filterNotNull(),
        )
    }

    override fun saveReference(reference: SourceReferenceDraft): SourceReference = db.write {
        val referenceId = storeReference(reference)
        SourceReferenceTable.selectAll().where { SourceReferenceTable.id eq referenceId }.single().toSourceReference()
    }

    override fun findReferenceContent(referenceId: Int): SourceReferenceDraft? = db.read {
        SourceReferenceTable.selectAll()
            .where { SourceReferenceTable.id eq referenceId }
            .singleOrNull()
            ?.let {
                SourceReferenceDraft(it[SourceReferenceTable.fileName], it[SourceReferenceTable.mediaType], it[SourceReferenceTable.content].bytes)
            }
    }

    override fun findByIds(ids: Collection<Int>): List<StoredSourceRecord> = db.read {
        SourceRecordTable.selectAll()
            .where { SourceRecordTable.id inList ids }
            .orderBy(SourceRecordTable.recordedAt to SortOrder.ASC, SourceRecordTable.id to SortOrder.ASC)
            .map { it.toStoredSourceRecord() }
    }

    /** The record of [source]'s type stored under [deduplicationKey], or null when there is none. */
    private fun findStored(source: SourceDescriptor, deduplicationKey: String): SourceRecord? =
        SourceRecordTable.selectAll()
            .where {
                (SourceRecordTable.sourceType eq source.type) and
                    (SourceRecordTable.deduplicationKey eq deduplicationKey)
            }
            .singleOrNull()
            ?.toSourceRecord()

    /** Stores [draft] as a record of [source] that [submittedBy] submitted in [household], readable as [access]. */
    private fun insert(
        source: SourceDescriptor,
        draft: SourceRecordDraft,
        submittedBy: UserId,
        household: HouseholdId,
        access: AccessControl,
    ): SourceRecord {
        val referenceId = draft.reference?.let(::storeReference)
        val id = SourceRecordTable.insert {
            it[sourceType] = source.type
            it[sourceName] = source.name
            it[content] = draft.content
            it[deduplicationKey] = draft.deduplicationKey
            it[recordedAt] = draft.recordedAt
            it[SourceRecordTable.submittedBy] = submittedBy.value
            it[householdId] = household.value
            it[visibility] = access.visibility.name
            it[SourceRecordTable.referenceId] = referenceId
        }[SourceRecordTable.id]
        access.allowedUserIds.forEach { allowedUserId ->
            SourceRecordViewerTable.insert {
                it[sourceRecordId] = id
                it[userId] = allowedUserId
            }
        }
        return draft.toSourceRecord(id, access)
    }

    private fun SourceRecordDraft.toSourceRecord(id: Int, access: AccessControl): SourceRecord =
        SourceRecord(
            id = id,
            deduplicationKey = deduplicationKey,
            content = content,
            access = access,
            reference = reference?.let { draft ->
                val stored = SourceReferenceTable.selectAll()
                    .where { SourceReferenceTable.sha256 eq draft.sha256 }
                    .single()
                stored.toSourceReference()
            },
        )

    /** The source record stored in this row, read inside the caller's transaction. */
    internal fun ResultRow.toSourceRecord(): SourceRecord =
        SourceRecord(
            id = this[SourceRecordTable.id],
            deduplicationKey = this[SourceRecordTable.deduplicationKey],
            content = this[SourceRecordTable.content],
            access = toAccess(),
            reference = this[SourceRecordTable.referenceId]?.let { referenceId ->
                SourceReferenceTable.selectAll()
                    .where { SourceReferenceTable.id eq referenceId }
                    .single()
                    .toSourceReference()
            },
        )

    /** The stored record in this row as the modules building on it read it, inside the caller's transaction. */
    private fun ResultRow.toStoredSourceRecord(): StoredSourceRecord =
        StoredSourceRecord(
            id = this[SourceRecordTable.id],
            source = SourceDescriptor(this[SourceRecordTable.sourceType], this[SourceRecordTable.sourceName]),
            submittedBy = UserId(this[SourceRecordTable.submittedBy]),
            household = HouseholdId(this[SourceRecordTable.householdId]),
            recordedAt = this[SourceRecordTable.recordedAt],
            content = this[SourceRecordTable.content],
            access = toAccess(),
        )

    /** The id of the stored file of [reference], storing it first when no file with its hash is stored. */
    private fun storeReference(reference: SourceReferenceDraft): Int {
        val existing = SourceReferenceTable.selectAll()
            .where { SourceReferenceTable.sha256 eq reference.sha256 }
            .singleOrNull()
        if (existing != null) return existing[SourceReferenceTable.id]
        return SourceReferenceTable.insert {
            it[fileName] = reference.fileName
            it[mediaType] = reference.mediaType
            it[size] = reference.size
            it[sha256] = reference.sha256
            it[content] = ExposedBlob(reference.bytes())
            it[createdAt] = System.currentTimeMillis()
        }[SourceReferenceTable.id]
    }

    private fun ResultRow.toSourceReference(): SourceReference = SourceReference(
        id = this[SourceReferenceTable.id],
        fileName = this[SourceReferenceTable.fileName],
        mediaType = this[SourceReferenceTable.mediaType],
        size = this[SourceReferenceTable.size],
        sha256 = this[SourceReferenceTable.sha256],
    )

    private fun ResultRow.toAccess(): AccessControl {
        val recordId = this[SourceRecordTable.id]
        val visibility = Visibility.valueOf(this[SourceRecordTable.visibility])
        val viewers = if (visibility == Visibility.HOUSEHOLD) emptySet() else {
            SourceRecordViewerTable.select(SourceRecordViewerTable.userId)
                .where { SourceRecordViewerTable.sourceRecordId eq recordId }
                .mapTo(linkedSetOf()) { it[SourceRecordViewerTable.userId] }
        }
        return AccessControl(visibility, viewers)
    }
}
